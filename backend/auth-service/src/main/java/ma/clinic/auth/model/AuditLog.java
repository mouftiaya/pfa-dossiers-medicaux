package ma.clinic.auth.model;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One line of the activity journal (who did what, when). */
@Entity
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Who did it (the username; for a failed login, the name that was tried). */
    @Column(nullable = false, updatable = false)
    private String username;

    @Column(nullable = false, updatable = false, length = 50)
    private String action;

    @Column(updatable = false, length = 500)
    private String details;

    /** What the action was about, e.g. "result:12" (added in version 8, nullable: older lines have none). */
    @Column(updatable = false, length = 120)
    private String resource;

    /** SUCCESS or FAILURE (nullable for older lines). */
    @Column(updatable = false, length = 20)
    private String outcome;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected AuditLog() {
    }

    public AuditLog(String username, String action, String details) {
        this.username = truncate(username, 255);
        this.action = truncate(action, 50);
        this.details = truncate(details, 500);
        this.createdAt = LocalDateTime.now();
    }

    public AuditLog(String username, String action, String resource, String outcome, String details) {
        this(username, action, details);
        this.resource = truncate(resource, 120);
        this.outcome = truncate(outcome, 20);
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return null;
        }
        return s.length() > max ? s.substring(0, max) : s;
    }

    public Long getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getAction() {
        return action;
    }

    public String getResource() {
        return resource;
    }

    public String getOutcome() {
        return outcome;
    }

    public String getDetails() {
        return details;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
