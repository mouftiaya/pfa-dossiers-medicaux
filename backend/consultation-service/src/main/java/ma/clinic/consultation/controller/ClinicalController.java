package ma.clinic.consultation.controller;

import java.util.List;

import jakarta.validation.Valid;
import ma.clinic.consultation.dto.ClinicalRequest;
import ma.clinic.consultation.dto.ClinicalResponse;
import ma.clinic.consultation.dto.DocumentDtos.AmendRequest;
import ma.clinic.consultation.dto.DocumentDtos.DocumentDto;
import ma.clinic.consultation.dto.DocumentDtos.DocumentSummary;
import ma.clinic.consultation.dto.DocumentDtos.ValidationResponse;
import ma.clinic.consultation.dto.LabDtos.LabRequestRequest;
import ma.clinic.consultation.dto.LabDtos.LabRequestResponse;
import ma.clinic.consultation.dto.PrescriptionDtos.PrescriptionRequest;
import ma.clinic.consultation.dto.PrescriptionDtos.PrescriptionResponse;
import ma.clinic.consultation.model.ConsultationAmendment;
import ma.clinic.consultation.model.DocumentType;
import ma.clinic.consultation.service.ClinicalService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Doctor-only endpoints for the clinical content, prescription, laboratory request, validation and amendment. */
@RestController
@RequestMapping("/api/consultations/{id}")
public class ClinicalController {

    private final ClinicalService service;
    private final ma.clinic.consultation.service.ObservationService observations;

    public ClinicalController(ClinicalService service, ma.clinic.consultation.service.ObservationService observations) {
        this.service = service;
        this.observations = observations;
    }

    @GetMapping("/clinical")
    public ClinicalResponse getClinical(@PathVariable Long id) {
        return service.getClinical(id);
    }

    @PutMapping("/clinical")
    public ClinicalResponse saveClinical(@PathVariable Long id, @Valid @RequestBody ClinicalRequest request,
                                         Authentication authentication) {
        return service.saveClinical(id, request, authentication.getName());
    }

    /** The measurements recorded during this consultation (404 when none). */
    @GetMapping("/observation")
    public ma.clinic.consultation.dto.ObservationDtos.ObservationDto observation(@PathVariable Long id) {
        return observations.ofConsultation(id).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                HttpStatus.NOT_FOUND, "No measurement recorded for this consultation"));
    }

    @GetMapping("/prescription")
    public PrescriptionResponse getPrescription(@PathVariable Long id) {
        return service.prescriptionResponse(id);
    }

    @PutMapping("/prescription")
    public PrescriptionResponse savePrescription(@PathVariable Long id, @Valid @RequestBody PrescriptionRequest request,
                                                 Authentication authentication) {
        return service.savePrescriptionResponse(id, request, authentication.getName());
    }

    @DeleteMapping("/prescription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePrescription(@PathVariable Long id, Authentication authentication) {
        service.deletePrescription(id, authentication.getName());
    }

    @GetMapping("/lab-request")
    public LabRequestResponse getLabRequest(@PathVariable Long id) {
        return service.labRequestResponse(id);
    }

    @PutMapping("/lab-request")
    public LabRequestResponse saveLabRequest(@PathVariable Long id, @Valid @RequestBody LabRequestRequest request,
                                             Authentication authentication) {
        return service.saveLabRequestResponse(id, request, authentication.getName());
    }

    @DeleteMapping("/lab-request")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLabRequest(@PathVariable Long id, Authentication authentication) {
        service.deleteLabRequest(id, authentication.getName());
    }

    @PostMapping("/validate")
    public ValidationResponse validate(@PathVariable Long id, Authentication authentication,
                                       @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return service.validate(id, authentication.getName(), authorization);
    }

    @PostMapping("/amend")
    public ClinicalResponse amend(@PathVariable Long id, @Valid @RequestBody AmendRequest request,
                                  Authentication authentication) {
        return service.amend(id, request.reason(), authentication.getName());
    }

    @GetMapping("/amendments")
    public List<ConsultationAmendment> amendments(@PathVariable Long id) {
        return service.amendmentsOf(id);
    }

    @GetMapping("/documents")
    public List<DocumentDto> documents(@PathVariable Long id) {
        return service.documentsOf(id).stream().map(DocumentDto::from).toList();
    }

    /** Everything the document section needs, in one call (status, counts, existing and missing documents). */
    @GetMapping("/documents/summary")
    public DocumentSummary summary(@PathVariable Long id) {
        return service.summary(id);
    }

    /** Safe recovery of missing official documents of a validated consultation; idempotent. */
    @PostMapping("/documents/recover")
    public List<DocumentDto> recover(@PathVariable Long id, Authentication authentication,
                                     @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        return service.recoverDocuments(id, authentication.getName(), authorization).stream().map(DocumentDto::from).toList();
    }

    /** Draft preview (watermarked "BROUILLON"); nothing is stored. type = CONSULTATION_REPORT, PRESCRIPTION, LAB_REQUEST. */
    @GetMapping("/documents/{type}/preview")
    public ResponseEntity<byte[]> preview(@PathVariable Long id, @PathVariable DocumentType type,
                                          @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        byte[] pdf = service.preview(id, type, authorization);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"apercu-" + type.name().toLowerCase() + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdf);
    }
}
