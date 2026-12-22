package ma.clinic.consultation.controller;

import java.util.List;

import ma.clinic.consultation.dto.ObservationDtos.ComparisonDto;
import ma.clinic.consultation.dto.ObservationDtos.ObservationDto;
import ma.clinic.consultation.dto.ObservationDtos.PatientSummaryDto;
import ma.clinic.consultation.dto.ObservationDtos.PointDto;
import ma.clinic.consultation.model.ObservationParameter;
import ma.clinic.consultation.service.ObservationService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Measurement history. The doctor reads everything of a patient; the patient reads only the short summary of his own
 * validated measurements (his id comes from the token, never from a parameter).
 */
@RestController
@RequestMapping("/api/observations")
public class ObservationController {

    private final ObservationService service;

    public ObservationController(ObservationService service) {
        this.service = service;
    }

    /** Complete history, oldest first. */
    @GetMapping
    public List<ObservationDto> history(@RequestParam Long patientId) {
        return service.history(patientId);
    }

    @GetMapping("/latest")
    public ObservationDto latest(@RequestParam Long patientId) {
        return service.latest(patientId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No measurement recorded for this patient"));
    }

    @GetMapping("/parameter")
    public List<PointDto> parameter(@RequestParam Long patientId, @RequestParam ObservationParameter name) {
        return service.parameterHistory(patientId, name);
    }

    /** Latest vs previous by default; previousId / currentId compare two chosen observations. */
    @GetMapping("/compare")
    public ComparisonDto compare(@RequestParam Long patientId, @RequestParam(required = false) Long previousId,
                                 @RequestParam(required = false) Long currentId) {
        if ((previousId == null) != (currentId == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Give both previousId and currentId, or neither");
        }
        return service.compare(patientId, previousId, currentId);
    }

    @GetMapping("/mine/summary")
    public PatientSummaryDto mine(Authentication authentication) {
        if (authentication.getPrincipal() instanceof Jwt jwt) {
            Object claim = jwt.getClaim("patientId");
            if (claim instanceof Number n) {
                return service.patientSummary(n.longValue());
            }
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not linked to a patient file");
    }
}
