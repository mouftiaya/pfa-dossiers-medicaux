package ma.clinic.notification.controller;

import java.util.List;

import jakarta.validation.Valid;
import ma.clinic.notification.client.AuditClient;
import ma.clinic.notification.dto.AlertDtos.ActionRequest;
import ma.clinic.notification.dto.AlertDtos.AlertDetailDto;
import ma.clinic.notification.dto.AlertDtos.AlertDto;
import ma.clinic.notification.dto.AlertDtos.EmailDraftDto;
import ma.clinic.notification.dto.AlertDtos.SendEmailRequest;
import ma.clinic.notification.dto.AlertDtos.SummaryDto;
import ma.clinic.notification.model.AlertSeverity;
import ma.clinic.notification.model.AlertStatus;
import ma.clinic.notification.service.AlertService;
import ma.clinic.notification.service.OutreachService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertService service;
    private final OutreachService outreach;

    private final AuditClient audit;

    public AlertController(AlertService service, OutreachService outreach, AuditClient audit) {
        this.service = service;
        this.outreach = outreach;
        this.audit = audit;
    }

    @GetMapping
    public List<AlertDto> list(@RequestParam(required = false) AlertStatus status,
                               @RequestParam(required = false) Long patientId,
                               @RequestParam(required = false) AlertSeverity severity,
                               @RequestParam(required = false) Boolean unread,
                               Authentication authentication) {
        return service.list(status, patientId, severity, unread, canSeeDetail(authentication));
    }

    @GetMapping("/summary")
    public SummaryDto summary(@RequestParam(required = false) Long patientId) {
        return service.summary(patientId);
    }

    @GetMapping("/{id}")
    public AlertDetailDto detail(@PathVariable Long id, Authentication authentication) {
        return service.detail(id, canSeeDetail(authentication));
    }

    /** Doctors and assistants: marks the alert as read (shared by the medical staff). */
    @PatchMapping("/{id}/read")
    public AlertDto markRead(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        return service.markRead(id, jwt.getSubject(), canSeeDetail(authentication));
    }

    @PatchMapping("/{id}/unread")
    public AlertDto markUnread(@PathVariable Long id, Authentication authentication) {
        return service.markUnread(id, canSeeDetail(authentication));
    }

    /** Marks every unread alert as read and returns how many were changed. */
    @PostMapping("/read-all")
    public java.util.Map<String, Integer> markAllRead(@AuthenticationPrincipal Jwt jwt) {
        return java.util.Map.of("updated", service.markAllRead(jwt.getSubject()));
    }

    /** Assistants only (SecurityConfig). */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        service.delete(id);
        audit.record(jwt.getSubject(), "ALERT_DELETE", "alert:" + id, "SUCCESS", null);
    }

    @PostMapping("/{id}/actions")
    public AlertDetailDto addAction(@PathVariable Long id, @Valid @RequestBody ActionRequest request,
                                    @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        AlertDetailDto result = service.addAction(id, request, jwt.getSubject(), canSeeDetail(authentication));
        audit.record(jwt.getSubject(), "ALERT_ACTION", "alert:" + id, "SUCCESS", request.type().name());
        return result;
    }

    /** Assistants only (SecurityConfig): the e-mail she can edit and send to the patient. */
    @GetMapping("/{id}/email-draft")
    public EmailDraftDto emailDraft(@PathVariable Long id) {
        return outreach.draft(id);
    }

    /** Assistants only (SecurityConfig): sends the (edited) e-mail and records the action "contacted". */
    @PostMapping("/{id}/send-email")
    public AlertDetailDto sendEmail(@PathVariable Long id, @Valid @RequestBody SendEmailRequest request,
                                    @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        AlertDetailDto result = outreach.sendEmail(id, request, jwt.getSubject(), canSeeDetail(authentication));
        audit.record(jwt.getSubject(), "ALERT_EMAIL", "alert:" + id, "SUCCESS", null);
        return result;
    }

    /** Privacy rule: a doctor never receives the detail text (it can contain individual values). */
    static boolean canSeeDetail(Authentication authentication) {
        return authentication == null || authentication.getAuthorities().stream()
                .noneMatch(a -> "ROLE_DOCTOR".equals(a.getAuthority()));
    }
}
