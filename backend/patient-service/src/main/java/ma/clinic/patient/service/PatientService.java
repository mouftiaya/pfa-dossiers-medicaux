package ma.clinic.patient.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ma.clinic.patient.dto.PatientRequest;
import ma.clinic.patient.dto.PatientRequest.AllergyEntry;
import ma.clinic.patient.model.Patient;
import ma.clinic.patient.model.PatientAllergy;
import ma.clinic.patient.repository.PatientRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Creates and updates patient files, with allergy validation and duplicate detection.
 * Deliberately NOT @Transactional: each repository call commits by itself, so the striped lock around
 * "check then save" really covers the moment where the new row becomes visible to the next registration.
 */
@Service
public class PatientService {

    /** Raised for a confirmed duplicate (code DUPLICATE_PATIENT) or a possible one (code POSSIBLE_DUPLICATE). */
    public static class DuplicatePatientException extends RuntimeException {
        private final String code;
        private final List<Map<String, Object>> existing;

        public DuplicatePatientException(String code, String message, List<Map<String, Object>> existing) {
            super(message);
            this.code = code;
            this.existing = existing;
        }

        public String code() {
            return code;
        }

        public List<Map<String, Object>> existing() {
            return existing;
        }
    }

    private final PatientRepository patients;
    private final KeyedLocks locks = new KeyedLocks(64);

    public PatientService(PatientRepository patients) {
        this.patients = patients;
    }

    public Patient create(PatientRequest request) {
        Patient patient = new Patient();
        apply(patient, request);
        return locks.run(lockKey(request), () -> {
            checkDuplicates(patient, request, true);
            try {
                return patients.saveAndFlush(patient);
            } catch (DataIntegrityViolationException e) { // the unique index on the CIN caught a concurrent insert
                throw new DuplicatePatientException("DUPLICATE_PATIENT", "Un patient avec ce CIN existe déjà.", List.of());
            }
        });
    }

    public Patient update(Patient patient, PatientRequest request) {
        apply(patient, request);
        return locks.run(lockKey(request), () -> {
            checkDuplicates(patient, request, false);
            try {
                return patients.saveAndFlush(patient);
            } catch (DataIntegrityViolationException e) {
                throw new DuplicatePatientException("DUPLICATE_PATIENT", "Un patient avec ce CIN existe déjà.", List.of());
            }
        });
    }

    private static String lockKey(PatientRequest r) {
        return DuplicateRules.normalizeName(r.firstName()) + "|" + DuplicateRules.normalizeName(r.lastName()) + "|"
                + r.dateOfBirth() + "|" + DuplicateRules.normalizeCin(r.cin());
    }

    private void checkDuplicates(Patient patient, PatientRequest request, boolean creating) {
        DuplicateRules.Person candidate = new DuplicateRules.Person(patient.getId(), request.firstName(),
                request.lastName(), request.dateOfBirth(), request.cin(), request.phone(), request.email());
        List<DuplicateRules.Person> pool = new ArrayList<>();
        String cin = DuplicateRules.normalizeCin(request.cin());
        if (cin != null) {
            patients.findByCin(cin).ifPresent(p -> pool.add(toPerson(p)));
        }
        patients.findByDateOfBirth(request.dateOfBirth()).forEach(p -> pool.add(toPerson(p)));
        DuplicateRules.Assessment a = DuplicateRules.assess(candidate, pool);
        switch (a.verdict()) {
            case BLOCK -> throw new DuplicatePatientException("DUPLICATE_PATIENT", a.reason(), describe(a));
            case WARN -> {
                // a possible duplicate only needs a confirmation when registering a NEW file
                if (creating && !Boolean.TRUE.equals(request.confirmPossibleDuplicate())) {
                    throw new DuplicatePatientException("POSSIBLE_DUPLICATE", a.reason(), describe(a));
                }
            }
            default -> { }
        }
    }

    private static DuplicateRules.Person toPerson(Patient p) {
        return new DuplicateRules.Person(p.getId(), p.getFirstName(), p.getLastName(), p.getDateOfBirth(), p.getCin(),
                p.getPhone(), p.getEmail());
    }

    private static List<Map<String, Object>> describe(DuplicateRules.Assessment a) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (DuplicateRules.Person p : a.matches()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.id());
            m.put("firstName", p.firstName());
            m.put("lastName", p.lastName());
            m.put("dateOfBirth", p.dateOfBirth());
            out.add(m);
        }
        return out;
    }

    private void apply(Patient patient, PatientRequest request) {
        patient.setFirstName(request.firstName().trim());
        patient.setLastName(request.lastName().trim());
        patient.setDateOfBirth(request.dateOfBirth());
        patient.setCin(DuplicateRules.normalizeCin(request.cin()));
        patient.setGender(request.gender());
        patient.setPhone(request.phone());
        patient.setEmail(request.email() == null || request.email().isBlank() ? null : request.email().trim());
        patient.setDiabetesType(request.diabetesType());
        patient.setMedicalHistory(request.medicalHistory());
        patient.setMedicalConditions(request.medicalConditions());
        patient.setEmergencyContactName(request.emergencyContactName());
        patient.setEmergencyContactPhone(request.emergencyContactPhone());
        patient.setEmergencyContactRelation(request.emergencyContactRelation());
        boolean woman = request.gender() != null && request.gender().trim().equalsIgnoreCase("F");
        patient.setPregnant(woman ? request.pregnant() : null);

        if (request.allergyEntries() == null && request.allergyStatus() == null) {
            // old clients: only the legacy free-text field is sent
            patient.setAllergies(request.allergies());
            return;
        }
        List<AllergyRules.Input> inputs = new ArrayList<>();
        if (request.allergyEntries() != null) {
            for (AllergyEntry e : request.allergyEntries()) {
                inputs.add(new AllergyRules.Input(e.code(), e.name(), e.reaction(), e.severity(), e.confirmed()));
            }
        }
        AllergyRules.Result result;
        try {
            result = AllergyRules.normalize(request.allergyStatus(), inputs);
        } catch (IllegalArgumentException e) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, e.getMessage());
        }
        if (request.allergyEntries() != null || result.entries().isEmpty()) {
            List<PatientAllergy> entities = new ArrayList<>();
            for (AllergyRules.Clean c : result.entries()) {
                PatientAllergy a = new PatientAllergy();
                a.setCode(c.code());
                a.setName(c.name());
                a.setCategory(c.category());
                a.setReaction(c.reaction());
                a.setSeverity(c.severity());
                a.setConfirmed(c.confirmed());
                entities.add(a);
            }
            if (request.allergyEntries() != null) {
                patient.replaceAllergyEntries(entities);
            }
        }
        patient.setAllergyStatus(result.status());
        // keep the legacy text in step: it is what the AI service, the internal endpoint and the old screens read
        patient.setAllergies(result.entries().isEmpty() ? (request.allergies() != null && request.allergyEntries() == null
                ? request.allergies() : null) : result.summary());
    }
}
