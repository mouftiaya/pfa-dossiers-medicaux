package ma.clinic.ai.dto;

import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.clinic.ai.model.SuggestionStatus;

public final class AiDtos {

    private AiDtos() {
    }

    public enum Decision {
        APPROVE,
        MODIFY,
        REJECT
    }

    /** consultationId is optional: if absent, the one stored on the lab result is used. */
    public record AnalysisRequest(
            @NotNull Long labResultId,
            Long consultationId) {
    }

    /** finalDiagnosis is required when the decision is MODIFY. */
    public record DecisionRequest(
            @NotNull Decision decision,
            @Size(max = 2000) String finalDiagnosis) {
    }

    public record AbnormalValue(
            String code,
            String label,
            Double value,
            String unit,
            String flag) {
    }

    /**
     * What the doctor receives. Everything is a suggestion: nothing here is a diagnosis or a prescription, and nothing is
     * written into the medical record until the doctor decides.
     */
    public record StructuredSuggestion(
            String summary,
            List<String> findings,
            List<AbnormalValue> abnormalValues,
            /** What the abnormal values may be worth looking at (cautious wording, never a diagnosis). */
            List<String> clinicalSignificance,
            /** Comparison with the earlier validated results of the same patient. */
            List<String> trends,
            List<String> questionsForDoctor,
            List<String> followUpTopics,
            List<String> warnings,
            List<String> limitations,
            List<String> missingInformation) {
    }

    public record AnalysisResponse(
            Long suggestionId,
            Long labResultId,
            List<AbnormalValue> abnormalValues,
            String suggestedDiagnosis,
            Double confidence,
            SuggestionStatus status,
            StructuredSuggestion structured) {
    }
}
