package ma.clinic.results.controller;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import ma.clinic.results.client.AuditClient;
import ma.clinic.results.dto.ResultDtos.ComparisonRow;
import ma.clinic.results.dto.ResultDtos.CorrectionRequest;
import ma.clinic.results.dto.ResultDtos.EvolutionResponse;
import ma.clinic.results.dto.ResultDtos.ParameterDto;
import ma.clinic.results.dto.ResultDtos.ResultDto;
import ma.clinic.results.dto.ResultDtos.ResultRequest;
import ma.clinic.results.dto.ResultDtos.UploadResponse;
import ma.clinic.results.dto.ResultDtos.ValuesRequest;
import ma.clinic.results.dto.TargetDtos.IndividualTargetDto;
import ma.clinic.results.dto.TargetDtos.IndividualTargetRequest;
import ma.clinic.results.dto.TargetDtos.ReferenceData;
import ma.clinic.results.dto.TargetDtos.TargetOverview;
import ma.clinic.results.service.ResultService;
import ma.clinic.results.service.TargetService;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/results")
public class ResultController {

    private final ResultService service;
    private final TargetService targets;
    private final AuditClient audit;

    public ResultController(ResultService service, TargetService targets, AuditClient audit) {
        this.service = service;
        this.targets = targets;
        this.audit = audit;
    }

    /** Catalogue of the known parameters (for the manual-entry form). */
    @GetMapping("/parameters")
    public List<ParameterDto> parameters() {
        return service.listParameters();
    }

    /** Results of one patient, most recent first. */
    @GetMapping
    public List<ResultDto> list(@RequestParam Long patientId) {
        return service.list(patientId);
    }

    @GetMapping("/{id}")
    public ResultDto get(@PathVariable Long id) {
        return service.get(id);
    }

    /** Manual entry (no file). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ResultDto create(@Valid @RequestBody ResultRequest request, Authentication authentication) {
        ResultDto created = service.createManual(request, authentication.getName());
        audit.record(authentication.getName(), "RESULT_CREATE", "result:" + created.id(), "SUCCESS", null);
        return created;
    }

    /** Upload of a PDF / image: the known parameters are extracted automatically when the document is readable. */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public UploadResponse upload(@RequestParam Long patientId,
                                 @RequestParam(required = false) Long consultationId,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate resultDate,
                                 @RequestParam("file") MultipartFile file,
                                 Authentication authentication) {
        UploadResponse uploaded = service.upload(patientId, consultationId, resultDate, file, authentication.getName());
        audit.record(authentication.getName(), "RESULT_UPLOAD", "patient:" + patientId, "SUCCESS", null);
        return uploaded;
    }

    /** Correction of the values (assistant or doctor) while the result is pending review. */
    @PutMapping("/{id}/values")
    public ResultDto replaceValues(@PathVariable Long id, @Valid @RequestBody ValuesRequest request) {
        return service.replaceValues(id, request.values());
    }

    /** Doctor only: sends the result back for correction. */
    @PostMapping("/{id}/request-correction")
    public ResultDto requestCorrection(@PathVariable Long id, @Valid @RequestBody CorrectionRequest request,
                                       Authentication authentication) {
        ResultDto dto = service.requestCorrection(id, request.note());
        audit.record(authentication.getName(), "RESULT_CORRECTION", "result:" + id, "SUCCESS", null);
        return dto;
    }

    /** Doctor only: validates the result. */
    @PostMapping("/{id}/validate")
    public ResultDto validate(@PathVariable Long id, Authentication authentication) {
        try {
            ResultDto dto = service.validate(id, authentication.getName());
            audit.record(authentication.getName(), "RESULT_VALIDATE", "result:" + id, "SUCCESS", null);
            return dto;
        } catch (org.springframework.web.server.ResponseStatusException e) { // e.g. empty result or INVALID value
            audit.record(authentication.getName(), "RESULT_VALIDATE", "result:" + id, "FAILURE", e.getStatusCode().toString());
            throw e;
        }
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, Authentication authentication) {
        service.delete(id);
        audit.record(authentication.getName(), "RESULT_DELETE", "result:" + id, "SUCCESS", null);
    }

    /** The original document (PDF / image). */
    @GetMapping("/{id}/file")
    public ResponseEntity<Resource> file(@PathVariable Long id) {
        return fileResponse(service, id);
    }

    /** Shared with the patient portal, which checks ownership before calling it. */
    static ResponseEntity<Resource> fileResponse(ResultService service, Long id) {
        Resource resource = service.loadFile(id);
        String name = service.fileDisplayName(id);
        // The real type comes from the stored file's extension, not from the user's file name
        String stored = service.storedFileName(id);
        MediaType type = stored.endsWith(".pdf") ? MediaType.APPLICATION_PDF
                : stored.endsWith(".png") ? MediaType.IMAGE_PNG
                : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(name).build().toString())
                .body(resource);
    }

    /** Validated values of one parameter over time (for the HbA1c / glycemia graph). */
    @GetMapping("/evolution")
    public EvolutionResponse evolution(@RequestParam Long patientId,
                                       @RequestParam String parameter,
                                       @RequestParam(required = false)
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false)
                                       @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.evolution(patientId, parameter, from, to);
    }

    /** Comparison of several validated results, e.g. /api/results/compare?ids=3,7 */
    @GetMapping("/compare")
    public List<ComparisonRow> compare(@RequestParam List<Long> ids) {
        return service.compare(ids);
    }

    // ---------- reference intervals, general targets and the diabetologist's individual targets ----------

    /** Every configured reference interval and general target, with its source and review status. */
    @GetMapping("/reference-data")
    public ReferenceData referenceData() {
        return targets.referenceData();
    }

    /** For one patient: the individual target, the general rule and which one is in force, per parameter. */
    @GetMapping("/patients/{patientId}/targets")
    public TargetOverview targets(@PathVariable Long patientId) {
        return targets.overview(patientId);
    }

    /** Doctor only: sets (a new version of) the individual target of a patient for a parameter. */
    @PutMapping("/patients/{patientId}/targets/{code}")
    public IndividualTargetDto setTarget(@PathVariable Long patientId, @PathVariable String code,
                                         @Valid @RequestBody IndividualTargetRequest request,
                                         Authentication authentication) {
        return targets.set(patientId, code, request, authentication.getName());
    }

    /** Doctor only: removes the individual target (the general rule applies again); history is kept. */
    @DeleteMapping("/patients/{patientId}/targets/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearTarget(@PathVariable Long patientId, @PathVariable String code) {
        targets.clear(patientId, code);
    }

    /** All versions of the individual target of a patient for a parameter, newest first. */
    @GetMapping("/patients/{patientId}/targets/{code}/history")
    public List<IndividualTargetDto> targetHistory(@PathVariable Long patientId, @PathVariable String code) {
        return targets.history(patientId, code);
    }
}
