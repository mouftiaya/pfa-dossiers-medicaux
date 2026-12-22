package ma.clinic.consultation.client;

import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/** Reads the identity of a patient from patient-service (internal endpoint, protected by X-Internal-Key). */
@Component
public class PatientClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Identity(Long id, String code, String firstName, String lastName, LocalDate dateOfBirth, String gender,
                           String diabetesType, String allergies) {
        public String fullName() {
            return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
        }
    }

    private final RestClient restClient;
    private final String internalKey;

    public PatientClient(RestClient.Builder loadBalancedBuilder,
                         @Value("${internal.api-key:change-this-internal-key-in-production}") String internalKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        this.restClient = loadBalancedBuilder.clone().baseUrl("http://patient-service").requestFactory(factory).build();
        this.internalKey = internalKey;
    }

    public Identity identity(Long patientId) {
        try {
            Identity identity = restClient.get().uri("/internal/patients/{id}/identity", patientId)
                    .header("X-Internal-Key", internalKey).retrieve().body(Identity.class);
            if (identity == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "patient-service returned no patient");
            }
            return identity;
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The patient record could not be read");
        }
    }
}
