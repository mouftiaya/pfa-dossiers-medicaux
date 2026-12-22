package ma.clinic.auth.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.clinic.auth.service.AuditService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Receives audit lines from the other services (who, what, on which resource, outcome, when). Never exposed by the
 * gateway; protected by the shared internal key. The lines must not contain medical values.
 */
@RestController
@RequestMapping("/internal/audit")
public class InternalAuditController {

    public record AuditEvent(@NotBlank @Size(max = 255) String username,
                             @NotBlank @Size(max = 50) String action,
                             @Size(max = 120) String resource,
                             @Size(max = 20) String outcome,
                             @Size(max = 500) String details) {
    }

    private final AuditService audit;
    private final String internalKey;

    public InternalAuditController(AuditService audit,
                                   @Value("${internal.api-key:change-this-internal-key-in-production}") String internalKey) {
        this.audit = audit;
        this.internalKey = internalKey;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void record(@RequestHeader(value = "X-Internal-Key", required = false) String key,
                       @Valid @RequestBody AuditEvent event) {
        if (key == null || !java.security.MessageDigest.isEqual(key.getBytes(), internalKey.getBytes())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Invalid internal key");
        }
        audit.log(event.username(), event.action(), event.resource(), event.outcome(), event.details());
    }
}
