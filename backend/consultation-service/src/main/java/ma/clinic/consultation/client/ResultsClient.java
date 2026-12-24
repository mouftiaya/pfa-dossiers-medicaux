package ma.clinic.consultation.client;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import ma.clinic.consultation.service.LabSummary;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Reads the laboratory results already recorded for a patient (the doctor's own token is forwarded). */
@Component
public class ResultsClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(Long id, LocalDate resultDate, String status, List<Value> values) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Value(Parameter parameter, Double value) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Parameter(String code, String label, String unit, Double refMin, Double refMax) {
    }

    private final RestClient restClient;

    public ResultsClient(RestClient.Builder loadBalancedBuilder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(5000);
        this.restClient = loadBalancedBuilder.clone().baseUrl("http://results-service").requestFactory(factory).build();
    }

    /** Validated values only, flattened for the report. Empty (never an error) when results-service is unreachable. */
    public List<LabSummary.Input> validatedValues(Long patientId, String token) {
        List<LabSummary.Input> out = new ArrayList<>();
        try {
            Result[] results = restClient.get().uri("/api/results?patientId={id}", patientId)
                    .headers(h -> h.setBearerAuth(token)).retrieve().body(Result[].class);
            if (results == null) {
                return out;
            }
            for (Result r : results) {
                boolean validated = "VALIDATED".equals(r.status());
                if (r.values() == null) {
                    continue;
                }
                for (Value v : r.values()) {
                    if (v.parameter() == null) {
                        continue;
                    }
                    Parameter p = v.parameter();
                    out.add(new LabSummary.Input(p.code(), p.label(), p.unit(), p.refMin(), p.refMax(), v.value(),
                            r.resultDate(), validated));
                }
            }
        } catch (RuntimeException e) { // the biological section is optional: the report is still produced without it
            return new ArrayList<>();
        }
        return out;
    }
}
