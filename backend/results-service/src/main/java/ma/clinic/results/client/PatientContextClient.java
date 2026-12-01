package ma.clinic.results.client;

import java.time.LocalDate;

import ma.clinic.results.interpretation.PatientContext;
import ma.clinic.results.interpretation.Sex;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Reads what the interpretation needs about a patient (birth date, sex, diabetes type, pregnancy) from patient-service
 * (internal endpoint, internal key). Never throws: when patient-service cannot be reached the context is
 * "unavailable" and no patient-dependent target is applied (nothing is guessed).
 */
@Component
public class PatientContextClient {

    private static final Logger log = LoggerFactory.getLogger(PatientContextClient.class);

    public record ClinicalContext(LocalDate dateOfBirth, String gender, String diabetesType, Boolean pregnant) {
    }

    private final RestClient restClient;
    private final String internalKey;

    public PatientContextClient(RestClient.Builder loadBalancedBuilder,
                                @Value("${internal.api-key:change-this-internal-key-in-production}") String internalKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        this.restClient = loadBalancedBuilder.clone()
                .baseUrl("http://patient-service")
                .requestFactory(factory)
                .build();
        this.internalKey = internalKey;
    }

    public PatientContext fetch(Long patientId) {
        try {
            ClinicalContext c = restClient.get()
                    .uri("/internal/patients/{id}/clinical-context", patientId)
                    .header("X-Internal-Key", internalKey)
                    .retrieve()
                    .body(ClinicalContext.class);
            if (c == null) {
                return PatientContext.unavailable();
            }
            return new PatientContext(c.dateOfBirth(), Sex.parse(c.gender()), c.diabetesType(), c.pregnant(), true);
        } catch (Exception e) {
            log.warn("Clinical context of patient {} unavailable: {}", patientId, e.getMessage());
            return PatientContext.unavailable();
        }
    }
}
