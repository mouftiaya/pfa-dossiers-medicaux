package ma.clinic.consultation.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import ma.clinic.consultation.client.AuditClient;
import ma.clinic.consultation.dto.ConsultationRequest;
import ma.clinic.consultation.dto.ConsultationResponse;
import ma.clinic.consultation.dto.DiagnosisRequest;
import ma.clinic.consultation.dto.StatusRequest;
import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.ConsultationStatus;
import ma.clinic.consultation.repository.ConsultationRepository;
import ma.clinic.consultation.service.ConsultationSearch;
import ma.clinic.consultation.service.ConsultationWorkflow;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
@RequestMapping("/api/consultations")
public class ConsultationController {

    private final ConsultationRepository consultations;
    private final AuditClient audit;
    private final ma.clinic.consultation.service.ConsultationGuard guard;

    public ConsultationController(ConsultationRepository consultations, AuditClient audit,
                                  ma.clinic.consultation.service.ConsultationGuard guard) {
        this.consultations = consultations;
        this.audit = audit;
        this.guard = guard;
    }

    /** Visit history of one patient, most recent first (unchanged URL and format; new fields are added). */
    @GetMapping
    public List<ConsultationResponse> listForPatient(@RequestParam Long patientId) {
        return consultations.findByPatientIdOrderByConsultationDateDescIdDesc(patientId).stream()
                .map(ConsultationResponse::from).toList();
    }

    /** Paged search: any combination of patient, doctor (username), status, dates and free text. */
    @GetMapping("/search")
    public Page<ConsultationResponse> search(@RequestParam(required = false) Long patientId,
                                             @RequestParam(required = false) String doctor,
                                             @RequestParam(required = false) ConsultationStatus status,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                             @RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        return page(ConsultationSearch.of(patientId, doctor, status, from, to, q), page, size);
    }

    /** Consultations recorded by the signed-in doctor. */
    @GetMapping("/mine")
    public Page<ConsultationResponse> mine(Authentication authentication,
                                           @RequestParam(required = false) ConsultationStatus status,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size) {
        return page(ConsultationSearch.of(null, authentication.getName(), status, null, null, null), page, size);
    }

    @GetMapping("/{id}")
    public ConsultationResponse get(@PathVariable Long id) {
        return ConsultationResponse.from(find(id));
    }

    /** Used by ai-service when the doctor approves or modifies a suggestion: updates only the diagnosis. */
    @PutMapping("/{id}/diagnosis")
    public ConsultationResponse updateDiagnosis(@PathVariable Long id, @Valid @RequestBody DiagnosisRequest request,
                                                Authentication authentication) {
        guard.assertNotValidated(id);
        Consultation consultation = find(id);
        consultation.setDiagnosis(request.diagnosis());
        Consultation saved = consultations.save(consultation);
        audit.record(authentication.getName(), "CONSULTATION_DIAGNOSIS", "consultation:" + id, "SUCCESS", null);
        return ConsultationResponse.from(saved);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConsultationResponse create(@Valid @RequestBody ConsultationRequest request, Authentication authentication) {
        ConsultationStatus status = ConsultationWorkflow.initialStatus(request.status());
        if (!ConsultationWorkflow.isAllowedAtCreation(status)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A consultation cannot be created as CANCELLED");
        }
        checkDate(status, request.consultationDate());
        Consultation consultation = new Consultation();
        consultation.setPatientId(request.patientId());
        consultation.setCreatedBy(authentication.getName()); // username from the JWT
        consultation.setStatus(status);
        if (status == ConsultationStatus.COMPLETED) {
            consultation.setCompletedBy(authentication.getName());
            consultation.setCompletedAt(LocalDateTime.now());
        }
        apply(consultation, request);
        Consultation saved = consultations.save(consultation);
        audit.record(authentication.getName(), "CONSULTATION_CREATE", "consultation:" + saved.getId(), "SUCCESS",
                "patient " + saved.getPatientId() + ", " + status);
        return ConsultationResponse.from(saved);
    }

    @PutMapping("/{id}")
    public ConsultationResponse update(@PathVariable Long id, @Valid @RequestBody ConsultationRequest request,
                                       Authentication authentication) {
        guard.assertNotValidated(id);
        Consultation consultation = find(id);
        // The status is changed only through PATCH /{id}/status; the date rule follows the current status.
        checkDate(consultation.getStatus(), request.consultationDate());
        apply(consultation, request);
        Consultation saved = consultations.save(consultation);
        audit.record(authentication.getName(), "CONSULTATION_UPDATE", "consultation:" + id, "SUCCESS", null);
        return ConsultationResponse.from(saved);
    }

    /** Moves the consultation along its life cycle: SCHEDULED -> IN_PROGRESS -> COMPLETED, or CANCELLED. */
    @PatchMapping("/{id}/status")
    public ConsultationResponse changeStatus(@PathVariable Long id, @Valid @RequestBody StatusRequest request,
                                             Authentication authentication) {
        guard.assertNotValidated(id);
        Consultation consultation = find(id);
        ConsultationStatus from = consultation.getStatus();
        ConsultationStatus to = request.status();
        if (!ConsultationWorkflow.canTransition(from, to)) {
            audit.record(authentication.getName(), "CONSULTATION_STATUS", "consultation:" + id, "FAILURE",
                    from + " -> " + to);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot change a consultation from " + from + " to " + to);
        }
        consultation.setStatus(to);
        if (to == ConsultationStatus.COMPLETED) { // the doctor finalizes the visit
            consultation.setCompletedBy(authentication.getName());
            consultation.setCompletedAt(LocalDateTime.now());
        }
        Consultation saved = consultations.save(consultation);
        if (to == ConsultationStatus.CANCELLED) {
            guard.markCancelled(id);
        }
        audit.record(authentication.getName(), "CONSULTATION_STATUS", "consultation:" + id, "SUCCESS", from + " -> " + to);
        return ConsultationResponse.from(saved);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication authentication) {
        guard.assertNotValidated(id);
        consultations.delete(find(id));
        audit.record(authentication.getName(), "CONSULTATION_DELETE", "consultation:" + id, "SUCCESS", null);
    }

    private Page<ConsultationResponse> page(org.springframework.data.jpa.domain.Specification<Consultation> spec,
                                            int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Order.desc("consultationDate"), Sort.Order.desc("id")));
        return consultations.findAll(spec, pageable).map(ConsultationResponse::from);
    }

    private void checkDate(ConsultationStatus status, LocalDate date) {
        String error = ConsultationWorkflow.validateDate(status, date, LocalDate.now());
        if (error != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error);
        }
    }

    private Consultation find(Long id) {
        return consultations.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Consultation not found"));
    }

    private void apply(Consultation c, ConsultationRequest r) {
        c.setConsultationDate(r.consultationDate());
        c.setReason(r.reason());
        c.setNotes(r.notes());
        c.setPrescribedAnalyses(r.prescribedAnalyses());
        c.setDiagnosis(r.diagnosis());
        c.setAppointmentTime(r.appointmentTime());
        c.setSymptoms(r.symptoms());
        c.setObservations(r.observations());
        c.setTreatment(r.treatment());
        c.setRecommendations(r.recommendations());
        c.setFollowUp(r.followUp());
        c.setFollowUpDate(r.followUpDate());
    }
}
