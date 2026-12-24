package ma.clinic.consultation.service;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.clinic.consultation.client.AuditClient;
import ma.clinic.consultation.dto.ClinicalRequest;
import ma.clinic.consultation.dto.ClinicalResponse;
import ma.clinic.consultation.dto.DocumentDtos.DocumentDto;
import ma.clinic.consultation.dto.DocumentDtos.ValidationResponse;
import ma.clinic.consultation.dto.LabDtos.LabRequestRequest;
import ma.clinic.consultation.dto.LabDtos.LabRequestResponse;
import ma.clinic.consultation.dto.DocumentDtos.ConsultationOverview;
import ma.clinic.consultation.dto.DocumentDtos.DocumentSummary;
import ma.clinic.consultation.dto.PrescriptionDtos.PrescriptionResponse;
import ma.clinic.consultation.dto.PrescriptionDtos.ItemRequest;
import ma.clinic.consultation.dto.PrescriptionDtos.PrescriptionRequest;
import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.ConsultationAmendment;
import ma.clinic.consultation.model.ConsultationRecord;
import ma.clinic.consultation.model.ConsultationStatus;
import ma.clinic.consultation.model.DocumentStatus;
import ma.clinic.consultation.model.DocumentType;
import ma.clinic.consultation.model.LabPriority;
import ma.clinic.consultation.model.LabRequest;
import ma.clinic.consultation.model.LaboratoryTest;
import ma.clinic.consultation.model.MedicalDocument;
import ma.clinic.consultation.model.Prescription;
import ma.clinic.consultation.model.PrescriptionItem;
import ma.clinic.consultation.repository.ConsultationAmendmentRepository;
import ma.clinic.consultation.repository.ConsultationRecordRepository;
import ma.clinic.consultation.repository.ConsultationRepository;
import ma.clinic.consultation.repository.LabRequestRepository;
import ma.clinic.consultation.repository.LaboratoryTestRepository;
import ma.clinic.consultation.repository.MedicalDocumentRepository;
import ma.clinic.consultation.repository.PrescriptionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Clinical life cycle of a consultation: draft content, prescription, laboratory request, validation (which
 * generates the documents) and controlled amendment. Everything that is clinical comes from the doctor; the service
 * only stores it, checks the rules and produces the documents.
 */
@Service
public class ClinicalService {

    private final ConsultationRepository consultations;
    private final ConsultationRecordRepository records;
    private final ConsultationAmendmentRepository amendments;
    private final PrescriptionRepository prescriptions;
    private final LabRequestRepository labRequests;
    private final LaboratoryTestRepository tests;
    private final MedicalDocumentRepository documents;
    private final DocumentService documentService;
    private final AuditClient audit;
    private final ObjectMapper mapper;
    private final ObservationService observationService;

    public ClinicalService(ConsultationRepository consultations, ConsultationRecordRepository records,
                           ConsultationAmendmentRepository amendments, PrescriptionRepository prescriptions,
                           LabRequestRepository labRequests, LaboratoryTestRepository tests,
                           MedicalDocumentRepository documents, DocumentService documentService, AuditClient audit,
                           ObjectMapper mapper, ObservationService observationService) {
        this.observationService = observationService;
        this.consultations = consultations;
        this.records = records;
        this.amendments = amendments;
        this.prescriptions = prescriptions;
        this.labRequests = labRequests;
        this.tests = tests;
        this.documents = documents;
        this.documentService = documentService;
        this.audit = audit;
        this.mapper = mapper;
    }

    // ------------------------------------------------------------------ clinical content

    @Transactional(readOnly = true)
    public ClinicalResponse getClinical(Long consultationId) {
        Consultation c = findConsultation(consultationId);
        ConsultationRecord record = records.findByConsultationId(consultationId).orElseGet(() -> blank(c));
        return ClinicalResponse.from(record);
    }

    @Transactional
    public ClinicalResponse saveClinical(Long consultationId, ClinicalRequest r, String user) {
        Consultation c = findConsultation(consultationId);
        ConsultationRecord record = editableRecord(c);
        record.setMainComplaint(clean(r.mainComplaint()));
        record.setDiabetesType(clean(r.diabetesType()));
        record.setDiabetesDuration(clean(r.diabetesDuration()));
        record.setPersonalHistory(clean(r.personalHistory()));
        record.setFamilyHistory(clean(r.familyHistory()));
        record.setAllergies(clean(r.allergies()));
        record.setCurrentTreatment(clean(r.currentTreatment()));
        record.setWeightKg(r.weightKg());
        record.setHeightCm(r.heightCm());
        record.setBmi(ClinicalRules.bmi(r.weightKg(), r.heightCm())); // computed, never typed
        record.setBloodPressure(clean(r.bloodPressure()));
        record.setHeartRate(r.heartRate());
        record.setCapillaryGlucoseMgDl(r.capillaryGlucoseMgDl());
        record.setClinicalObservations(clean(r.clinicalObservations()));
        record.setGlycemicAssessment(clean(r.glycemicAssessment()));
        record.setHypoHyperHistory(clean(r.hypoHyperHistory()));
        record.setAssessment(clean(r.assessment()));
        record.setConclusion(clean(r.conclusion()));
        record.setRecommendations(clean(r.recommendations()));
        record.setTreatmentInstructions(clean(r.treatmentInstructions()));
        record.setFollowUp(clean(r.followUp()));
        record.setNextAppointment(r.nextAppointment());
        record.setAdditionalNotes(clean(r.additionalNotes()));
        ConsultationRecord saved = records.save(record);
        // the measurements of this visit become their own observation (earlier visits are never touched)
        observationService.recordForConsultation(c, new ObservationRules.Input(r.weightKg(), r.heightCm(),
                r.bloodPressure(), r.heartRate(), r.capillaryGlucoseMgDl()), user);
        audit.record(user, "CONSULTATION_CLINICAL_SAVE", "consultation:" + consultationId, "SUCCESS", "v" + saved.getVersion());
        return ClinicalResponse.from(saved);
    }

    // ------------------------------------------------------------------ prescription

    @Transactional(readOnly = true)
    public Prescription getPrescription(Long consultationId) {
        findConsultation(consultationId);
        return prescriptions.findByConsultationId(consultationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No prescription for this consultation"));
    }

    /** Mapped inside the transaction: open-in-view is off, so lazy collections cannot be read by the controller. */
    @Transactional(readOnly = true)
    public PrescriptionResponse prescriptionResponse(Long consultationId) {
        return PrescriptionResponse.from(getPrescription(consultationId));
    }

    @Transactional
    public PrescriptionResponse savePrescriptionResponse(Long consultationId, PrescriptionRequest request, String user) {
        return PrescriptionResponse.from(savePrescription(consultationId, request, user));
    }

    @Transactional
    public Prescription savePrescription(Long consultationId, PrescriptionRequest request, String user) {
        Consultation c = findConsultation(consultationId);
        editableRecord(c);
        Prescription rx = prescriptions.findByConsultationId(consultationId).orElseGet(() -> {
            Prescription p = new Prescription();
            p.setConsultationId(consultationId);
            p.setPatientId(c.getPatientId());
            p.setCreatedBy(user);
            return p;
        });
        rx.setStatus(DocumentStatus.DRAFT);
        rx.setAdditionalInstructions(clean(request.additionalInstructions()));
        rx.setNextAppointment(request.nextAppointment());
        List<PrescriptionItem> items = new ArrayList<>();
        if (request.items() != null) {
            for (ItemRequest i : request.items()) {
                PrescriptionItem item = new PrescriptionItem();
                item.setMedicationName(i.medicationName().trim());
                item.setDosage(clean(i.dosage()));
                item.setPharmaceuticalForm(clean(i.pharmaceuticalForm()));
                item.setRoute(clean(i.route()));
                item.setFrequency(clean(i.frequency()));
                item.setInstructions(clean(i.instructions()));
                item.setDuration(clean(i.duration()));
                item.setQuantity(clean(i.quantity()));
                item.setNotes(clean(i.notes()));
                items.add(item);
            }
        }
        rx.replaceItems(items);
        Prescription saved = prescriptions.save(rx);
        if (saved.getNumber() == null) {
            saved.setNumber(ClinicalRules.number("ORD", Year.now().getValue(), saved.getId()));
        }
        audit.record(user, "PRESCRIPTION_SAVE", "consultation:" + consultationId, "SUCCESS", items.size() + " item(s)");
        return saved;
    }

    @Transactional
    public void deletePrescription(Long consultationId, String user) {
        Consultation c = findConsultation(consultationId);
        editableRecord(c);
        prescriptions.findByConsultationId(consultationId).ifPresent(prescriptions::delete);
        audit.record(user, "PRESCRIPTION_DELETE", "consultation:" + consultationId, "SUCCESS", null);
    }

    // ------------------------------------------------------------------ laboratory request

    @Transactional(readOnly = true)
    public LabRequest getLabRequest(Long consultationId) {
        findConsultation(consultationId);
        return labRequests.findByConsultationId(consultationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No laboratory request for this consultation"));
    }

    @Transactional(readOnly = true)
    public LabRequestResponse labRequestResponse(Long consultationId) {
        return LabRequestResponse.from(getLabRequest(consultationId));
    }

    @Transactional
    public LabRequestResponse saveLabRequestResponse(Long consultationId, LabRequestRequest request, String user) {
        return LabRequestResponse.from(saveLabRequest(consultationId, request, user));
    }

    /** Stores exactly the tests the doctor selected (unknown or deactivated codes are refused, nothing is added). */
    @Transactional
    public LabRequest saveLabRequest(Long consultationId, LabRequestRequest request, String user) {
        Consultation c = findConsultation(consultationId);
        editableRecord(c);
        Set<String> codes = new LinkedHashSet<>();
        if (request.testCodes() != null) {
            request.testCodes().forEach(code -> codes.add(code.trim().toUpperCase(java.util.Locale.ROOT)));
        }
        List<LaboratoryTest> selected = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        for (String code : codes) {
            LaboratoryTest t = tests.findByCode(code).orElse(null);
            if (t == null) {
                problems.add(code + " (unknown)");
            } else if (!t.isActive()) {
                problems.add(code + " (deactivated)");
            } else {
                selected.add(t);
            }
        }
        if (!problems.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid tests: " + String.join(", ", problems));
        }
        LabRequest lab = labRequests.findByConsultationId(consultationId).orElseGet(() -> {
            LabRequest l = new LabRequest();
            l.setConsultationId(consultationId);
            l.setPatientId(c.getPatientId());
            l.setCreatedBy(user);
            return l;
        });
        lab.setStatus(DocumentStatus.DRAFT);
        lab.setPriority(request.priority() == null ? LabPriority.ROUTINE : request.priority());
        lab.setClinicalIndication(clean(request.clinicalIndication()));
        lab.setAdditionalInstructions(clean(request.additionalInstructions()));
        lab.replaceTests(selected);
        LabRequest saved = labRequests.save(lab);
        if (saved.getNumber() == null) {
            saved.setNumber(ClinicalRules.number("LAB", Year.now().getValue(), saved.getId()));
        }
        audit.record(user, "LAB_REQUEST_SAVE", "consultation:" + consultationId, "SUCCESS", selected.size() + " test(s)");
        return saved;
    }

    @Transactional
    public void deleteLabRequest(Long consultationId, String user) {
        Consultation c = findConsultation(consultationId);
        editableRecord(c);
        labRequests.findByConsultationId(consultationId).ifPresent(labRequests::delete);
        audit.record(user, "LAB_REQUEST_DELETE", "consultation:" + consultationId, "SUCCESS", null);
    }

    // ------------------------------------------------------------------ validation and amendment

    /** Validates the consultation (and its prescription / laboratory request) and generates the documents. */
    @Transactional
    public ValidationResponse validate(Long consultationId, String user, String token) {
        Consultation c = findConsultation(consultationId);
        ConsultationRecord record = records.findByConsultationId(consultationId).orElseGet(() -> records.save(blank(c)));
        Prescription rx = prescriptions.findByConsultationId(consultationId).orElse(null);
        LabRequest lab = labRequests.findByConsultationId(consultationId).orElse(null);
        int meds = rx == null ? 0 : rx.getItems().size();
        int named = rx == null ? 0 : (int) rx.getItems().stream()
                .filter(i -> i.getMedicationName() != null && !i.getMedicationName().isBlank()).count();
        int selected = lab == null ? 0 : lab.getItems().size();

        List<String> problems = ClinicalRules.validationProblems(record.getStatus(),
                c.getStatus() == ConsultationStatus.CANCELLED, c.getReason(), rx != null, named, meds, lab != null, selected);
        if (!problems.isEmpty()) {
            audit.record(user, "CONSULTATION_VALIDATE", "consultation:" + consultationId, "FAILURE", problems.get(0));
            throw new ResponseStatusException(HttpStatus.CONFLICT, String.join("; ", problems));
        }

        LocalDateTime now = LocalDateTime.now();
        record.setStatus(DocumentStatus.VALIDATED);
        record.setValidatedBy(user);
        record.setValidatedAt(now);
        records.save(record);

        // An empty prescription or laboratory request is discarded: no empty document is ever produced.
        if (rx != null && meds == 0) {
            prescriptions.delete(rx);
            rx = null;
        }
        if (lab != null && selected == 0) {
            labRequests.delete(lab);
            lab = null;
        }
        if (rx != null) {
            rx.setStatus(DocumentStatus.VALIDATED);
            rx.setValidatedBy(user);
            rx.setValidatedAt(now);
            prescriptions.save(rx);
        }
        if (lab != null) {
            lab.setStatus(DocumentStatus.VALIDATED);
            lab.setValidatedBy(user);
            lab.setValidatedAt(now);
            labRequests.save(lab);
        }
        if (c.getStatus() != ConsultationStatus.COMPLETED) { // validating is the doctor's way of finishing the visit
            c.setStatus(ConsultationStatus.COMPLETED);
            c.setCompletedBy(user);
            c.setCompletedAt(now);
            consultations.save(c);
        }

        observationService.setValidated(consultationId, true);
        List<MedicalDocument> generated = documentService.generateOfficial(c, record, rx, lab, user, token);
        audit.record(user, "CONSULTATION_VALIDATE", "consultation:" + consultationId, "SUCCESS",
                generated.size() + " document(s), v" + record.getVersion());
        return new ValidationResponse(consultationId, record.getStatus(), record.getVersion(),
                generated.stream().map(DocumentDto::from).toList());
    }

    /**
     * Controlled correction of a validated consultation: the reason and the previous content are kept in the amendment
     * history, the record goes back to DRAFT with a new version number, and the doctor validates it again. The
     * documents already issued stay available (as previous versions) and are superseded by the new validation.
     */
    @Transactional
    public ClinicalResponse amend(Long consultationId, String reason, String user) {
        Consultation c = findConsultation(consultationId);
        ConsultationRecord record = records.findByConsultationId(consultationId)
                .filter(r -> r.getStatus() == DocumentStatus.VALIDATED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "Only a validated consultation can be amended"));
        ConsultationAmendment amendment = new ConsultationAmendment();
        amendment.setConsultationId(consultationId);
        amendment.setVersionBefore(record.getVersion());
        amendment.setAmendedBy(user);
        amendment.setReason(reason.trim());
        amendment.setCreatedAt(LocalDateTime.now());
        try {
            String snapshot = mapper.writeValueAsString(ClinicalResponse.from(record));
            amendment.setSnapshot(snapshot.length() > 10000 ? snapshot.substring(0, 10000) : snapshot);
        } catch (JsonProcessingException e) {
            amendment.setSnapshot(null);
        }
        amendments.save(amendment);

        record.setStatus(DocumentStatus.DRAFT);
        record.setVersion(record.getVersion() + 1);
        record.setValidatedBy(null);
        record.setValidatedAt(null);
        ConsultationRecord saved = records.save(record);
        observationService.setValidated(consultationId, false);
        prescriptions.findByConsultationId(consultationId).ifPresent(p -> {
            p.setStatus(DocumentStatus.DRAFT);
            prescriptions.save(p);
        });
        labRequests.findByConsultationId(consultationId).ifPresent(l -> {
            l.setStatus(DocumentStatus.DRAFT);
            labRequests.save(l);
        });
        audit.record(user, "CONSULTATION_AMEND", "consultation:" + c.getId(), "SUCCESS", "v" + amendment.getVersionBefore());
        return ClinicalResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<ConsultationAmendment> amendmentsOf(Long consultationId) {
        findConsultation(consultationId);
        return amendments.findByConsultationIdOrderByCreatedAtDesc(consultationId);
    }

    // ------------------------------------------------------------------ documents

    @Transactional(readOnly = true)
    public List<MedicalDocument> documentsOf(Long consultationId) {
        findConsultation(consultationId);
        return documents.findByConsultationIdOrderByCreatedAtDesc(consultationId);
    }

    /**
     * Everything the document section needs in ONE call, built from persisted data: the status, how many medications
     * and tests are stored, which official documents exist, and which are missing (recoverable).
     */
    @Transactional(readOnly = true)
    public DocumentSummary summary(Long consultationId) {
        Consultation c = findConsultation(consultationId);
        ConsultationRecord record = records.findByConsultationId(consultationId).orElse(null);
        Prescription rx = prescriptions.findByConsultationId(consultationId).orElse(null);
        LabRequest lab = labRequests.findByConsultationId(consultationId).orElse(null);
        int meds = rx == null ? 0 : rx.getItems().size();
        int tst = lab == null ? 0 : lab.getItems().size();
        List<MedicalDocument> all = documents.findByConsultationIdOrderByCreatedAtDesc(consultationId);
        boolean validated = record != null && record.getStatus() == DocumentStatus.VALIDATED;
        List<DocumentType> missing = new ArrayList<>();
        if (validated) {
            for (DocumentType t : ClinicalRules.expectedTypes(meds, tst)) {
                if (all.stream().noneMatch(d -> d.getType() == t && d.getSupersededAt() == null)) {
                    missing.add(t);
                }
            }
        }
        return new DocumentSummary(consultationId, record == null ? null : record.getConsultationNumber(),
                record == null ? DocumentStatus.DRAFT : record.getStatus(), c.getStatus().name(),
                record == null ? 0 : record.getVersion(), meds, tst,
                all.stream().map(DocumentDto::from).toList(), missing);
    }

    /** Counts for the compact history of one patient (three queries, not one per consultation). */
    @Transactional(readOnly = true)
    public List<ConsultationOverview> overviewOfPatient(Long patientId) {
        List<Consultation> list = consultations.findByPatientIdOrderByConsultationDateDescIdDesc(patientId);
        java.util.Map<Long, ConsultationRecord> recs = new java.util.HashMap<>();
        records.findByConsultationIdIn(list.stream().map(Consultation::getId).toList())
                .forEach(r -> recs.put(r.getConsultationId(), r));
        java.util.Map<Long, Integer> meds = new java.util.HashMap<>();
        prescriptions.findByPatientId(patientId).forEach(p -> meds.put(p.getConsultationId(), p.getItems().size()));
        java.util.Map<Long, Integer> tst = new java.util.HashMap<>();
        labRequests.findByPatientId(patientId).forEach(l -> tst.put(l.getConsultationId(), l.getItems().size()));
        java.util.Map<Long, Integer> docs = new java.util.HashMap<>();
        documents.findByPatientIdOrderByCreatedAtDesc(patientId).stream().filter(d -> d.getSupersededAt() == null)
                .forEach(d -> docs.merge(d.getConsultationId(), 1, Integer::sum));
        List<ConsultationOverview> out = new ArrayList<>();
        for (Consultation c : list) {
            ConsultationRecord r = recs.get(c.getId());
            String ref = r != null && r.getConsultationNumber() != null ? r.getConsultationNumber()
                    : ClinicalRules.number("CS", c.getConsultationDate() == null ? Year.now().getValue()
                    : c.getConsultationDate().getYear(), c.getId());
            out.add(new ConsultationOverview(c.getId(), ref, r == null ? DocumentStatus.DRAFT : r.getStatus(),
                    meds.getOrDefault(c.getId(), 0), tst.getOrDefault(c.getId(), 0), docs.getOrDefault(c.getId(), 0)));
        }
        return out;
    }

    /**
     * Safe recovery: a VALIDATED consultation whose official documents are missing gets exactly the missing ones,
     * generated from the stored data. Existing documents are not touched, the medical content is not modified,
     * nothing is duplicated (calling it twice produces nothing the second time).
     */
    @Transactional
    public List<MedicalDocument> recoverDocuments(Long consultationId, String user, String token) {
        Consultation c = findConsultation(consultationId);
        ConsultationRecord record = records.findByConsultationId(consultationId)
                .filter(r -> r.getStatus() == DocumentStatus.VALIDATED)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT,
                        "Documents are only generated for a validated consultation"));
        Prescription rx = prescriptions.findByConsultationId(consultationId).orElse(null);
        LabRequest lab = labRequests.findByConsultationId(consultationId).orElse(null);
        int meds = rx == null ? 0 : rx.getItems().size();
        int tst = lab == null ? 0 : lab.getItems().size();
        List<DocumentType> missing = new ArrayList<>();
        for (DocumentType t : ClinicalRules.expectedTypes(meds, tst)) {
            if (documents.findByConsultationIdAndTypeAndSupersededAtIsNull(consultationId, t).isEmpty()) {
                missing.add(t);
            }
        }
        if (missing.isEmpty()) {
            return List.of();
        }
        List<MedicalDocument> created = documentService.generateOfficial(c, record, rx, lab, user, token,
                java.util.Set.copyOf(missing));
        audit.record(user, "DOCUMENTS_RECOVER", "consultation:" + consultationId, "SUCCESS", created.size() + " document(s)");
        return created;
    }

    @Transactional(readOnly = true)
    public byte[] preview(Long consultationId, DocumentType type, String token) {
        Consultation c = findConsultation(consultationId);
        ConsultationRecord record = records.findByConsultationId(consultationId).orElseGet(() -> blank(c));
        return documentService.preview(c, record, prescriptions.findByConsultationId(consultationId).orElse(null),
                labRequests.findByConsultationId(consultationId).orElse(null), type, token);
    }

    // ------------------------------------------------------------------ helpers

    private Consultation findConsultation(Long id) {
        return consultations.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Consultation not found"));
    }

    /** The draft record of the consultation (created when needed); refuses anything that is not editable. */
    private ConsultationRecord editableRecord(Consultation c) {
        if (c.getStatus() == ConsultationStatus.CANCELLED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A cancelled consultation cannot be edited");
        }
        ConsultationRecord record = records.findByConsultationId(c.getId()).orElseGet(() -> records.save(blank(c)));
        if (!ClinicalRules.isEditable(record.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "The consultation is " + record.getStatus() + ": use the amendment process to correct a validated one");
        }
        return record;
    }

    private ConsultationRecord blank(Consultation c) {
        ConsultationRecord r = new ConsultationRecord();
        r.setConsultationId(c.getId());
        r.setStatus(DocumentStatus.DRAFT);
        r.setVersion(1);
        r.setDoctor(c.getCreatedBy());
        r.setConsultationNumber(ClinicalRules.number("CS", c.getConsultationDate() == null
                ? Year.now().getValue() : c.getConsultationDate().getYear(), c.getId()));
        return r;
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
