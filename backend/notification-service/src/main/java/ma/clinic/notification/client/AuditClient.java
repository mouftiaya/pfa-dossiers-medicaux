package ma.clinic.notification.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Sends one audit line (actor, action, resource, outcome, time) to the activity journal of auth-service.
 * Best effort: a failure is logged without any medical content and never blocks the business operation.
 */
@Component
public class AuditClient {

    private static final Logger log = LoggerFactory.getLogger(AuditClient.class);

    public record AuditEvent(String username, String action, String resource, String outcome, String details) {
    }

    private final RestClient restClient;
    private final String internalKey;

    public AuditClient(RestClient.Builder loadBalancedBuilder,
                       @Value("${internal.api-key:change-this-internal-key-in-production}") String internalKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1500);
        factory.setReadTimeout(1500);
        this.restClient = loadBalancedBuilder.clone().baseUrl("http://auth-service").requestFactory(factory).build();
        this.internalKey = internalKey;
    }

    /** outcome is SUCCESS or FAILURE; details must not contain medical values. */
    public void record(String username, String action, String resource, String outcome, String details) {
        try {
            restClient.post()
                    .uri("/internal/audit")
                    .header("X-Internal-Key", internalKey)
                    .body(new AuditEvent(username, action, resource, outcome, details))
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            log.warn("Audit line {} could not be sent to auth-service: {}", action, e.getMessage());
        }
    }
}
