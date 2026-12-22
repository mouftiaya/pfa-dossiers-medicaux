package ma.clinic.patient.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import ma.clinic.patient.client.AuditClient;
import ma.clinic.patient.dto.PatientRequest;
import ma.clinic.patient.dto.PatientResponse;
import ma.clinic.patient.model.DiabetesType;
import ma.clinic.patient.service.AllergyCatalogue;
import ma.clinic.patient.service.PatientSearch;
import ma.clinic.patient.service.PatientService;
import ma.clinic.patient.model.Patient;
import ma.clinic.patient.repository.PatientRepository;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/patients")
public class PatientController {

    private final PatientRepository patients;
    private final PatientService service;
    private final AuditClient audit;

    public PatientController(PatientRepository patients, AuditClient audit, PatientService service) {
        this.service = service;
        this.patients = patients;
        this.audit = audit;
    }

    @GetMapping
    public List<PatientResponse> list(@RequestParam(required = false) String search) {
        List<Patient> found = (search == null || search.isBlank())
                ? patients.findAll(Sort.by("lastName", "firstName"))
                : patients.search(search.trim());
        return found.stream().map(PatientResponse::from).toList();
    }

    /** Paged list with search by name and optional diabetes type (the unpaged list above is unchanged). */
    @GetMapping("/page")
    public Page<PatientResponse> page(@RequestParam(required = false) String q,
                                      @RequestParam(required = false) DiabetesType diabetesType,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by("lastName", "firstName"));
        return patients.findAll(PatientSearch.of(q, diabetesType), pageable).map(PatientResponse::from);
    }

    /** The patient portal: a PATIENT reads only his own file (the id comes from the token, never from the request). */
    @GetMapping("/me")
    public PatientResponse me(@AuthenticationPrincipal Jwt jwt) {
        Number patientId = jwt.getClaim("patientId");
        if (patientId == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not linked to a patient file");
        }
        return PatientResponse.from(find(patientId.longValue()));
    }

    @GetMapping("/{id}")
    public PatientResponse get(@PathVariable Long id) {
        return PatientResponse.from(find(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PatientResponse create(@Valid @RequestBody PatientRequest request, Authentication authentication) {
        Patient saved = service.create(request);
        audit.record(authentication.getName(), "PATIENT_CREATE", "patient:" + saved.getId(), "SUCCESS", null);
        return PatientResponse.from(saved);
    }

    @PutMapping("/{id}")
    public PatientResponse update(@PathVariable Long id, @Valid @RequestBody PatientRequest request,
                                 Authentication authentication) {
        Patient saved = service.update(find(id), request);
        audit.record(authentication.getName(), "PATIENT_UPDATE", "patient:" + id, "SUCCESS", null);
        return PatientResponse.from(saved);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication authentication) {
        patients.delete(find(id));
        audit.record(authentication.getName(), "PATIENT_DELETE", "patient:" + id, "SUCCESS", null);
    }

    private Patient find(Long id) {
        return patients.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Patient not found"));
    }

    /** Allergy catalogue for the multi-select field (starting list, extensible in AllergyCatalogue). */
    @GetMapping("/allergy-catalogue")
    public List<AllergyCatalogue.Entry> allergyCatalogue() {
        return AllergyCatalogue.entries();
    }

    /** 409 with a machine-readable code: DUPLICATE_PATIENT (blocked) or POSSIBLE_DUPLICATE (needs confirmation). */
    @ExceptionHandler(PatientService.DuplicatePatientException.class)
    public ResponseEntity<Map<String, Object>> duplicate(PatientService.DuplicatePatientException e) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", 409);
        body.put("code", e.code());
        body.put("message", e.getMessage());
        body.put("existingPatients", e.existing());
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }
}
