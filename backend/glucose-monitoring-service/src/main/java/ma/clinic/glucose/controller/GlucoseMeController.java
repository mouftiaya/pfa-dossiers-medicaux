package ma.clinic.glucose.controller;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import ma.clinic.glucose.dto.GlucoseDtos.ImportResultDto;
import ma.clinic.glucose.dto.GlucoseDtos.MeasurementDto;
import ma.clinic.glucose.dto.GlucoseDtos.MeasurementRequest;
import ma.clinic.glucose.dto.GlucoseDtos.StatsDto;
import ma.clinic.glucose.dto.GlucoseDtos.TargetDto;
import ma.clinic.glucose.logic.StatsPeriod;
import ma.clinic.glucose.service.GlucoseService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** Patient portal: the patientId ALWAYS comes from the JWT claim, never from the request. */
@RestController
@RequestMapping("/api/glucose/me")
public class GlucoseMeController {

    private final GlucoseService service;

    public GlucoseMeController(GlucoseService service) {
        this.service = service;
    }

    @GetMapping("/measurements")
    public List<MeasurementDto> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "from", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(name = "to", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.list(patientId(jwt), from, to);
    }

    @PostMapping("/measurements")
    @ResponseStatus(HttpStatus.CREATED)
    public MeasurementDto create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody MeasurementRequest request) {
        return service.create(patientId(jwt), request);
    }

    /** CSV file exported from a glucose meter or an app: date, time, value (mg/dL or mmol/L), moment, note. */
    @PostMapping(value = "/import", consumes = "multipart/form-data")
    public ImportResultDto importCsv(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) {
        Long patientId = patientId(jwt);
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Le fichier est vide");
        }
        if (file.getSize() > 1_000_000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier trop volumineux (1 Mo maximum)");
        }
        try {
            String text = new String(file.getBytes(), java.nio.charset.StandardCharsets.UTF_8);
            if (text.indexOf('\uFFFD') >= 0) { // not UTF-8 (typical Excel export): read it as Windows-1252
                text = new String(file.getBytes(), java.nio.charset.Charset.forName("windows-1252"));
            }
            return service.importCsv(patientId, text);
        } catch (java.io.IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Fichier illisible");
        }
    }

    @PutMapping("/measurements/{id}")
    public MeasurementDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id,
                                 @Valid @RequestBody MeasurementRequest request) {
        return service.update(patientId(jwt), id, request);
    }

    @DeleteMapping("/measurements/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        service.delete(patientId(jwt), id);
    }

    @GetMapping("/stats")
    public StatsDto stats(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(name = "period") StatsPeriod period,
            @RequestParam(name = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.stats(patientId(jwt), period, date);
    }

    @GetMapping("/target")
    public TargetDto target(@AuthenticationPrincipal Jwt jwt) {
        return service.getTarget(patientId(jwt));
    }

    private Long patientId(Jwt jwt) {
        Number n = jwt.getClaim("patientId");
        if (n == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Token has no patientId");
        }
        return n.longValue();
    }
}
