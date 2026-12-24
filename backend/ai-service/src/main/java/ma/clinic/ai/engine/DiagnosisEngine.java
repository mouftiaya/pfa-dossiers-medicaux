package ma.clinic.ai.engine;

import java.util.List;

import ma.clinic.ai.client.ResultsClient.ResultSnapshot;
import ma.clinic.ai.dto.AiDtos.StructuredSuggestion;
import ma.clinic.ai.glucose.GlucoseWindow;
import org.springframework.stereotype.Component;

/**
 * Rule-based help to interpretation (no trained model): each sentence of a suggestion comes from one visible rule,
 * see {@link SuggestionBuilder}. Since version 8 it no longer re-implements diabetes thresholds: it relies on the
 * interpretation of results-service, which separates the laboratory reference interval from the patient's therapeutic
 * target and from the critical limits. It never diagnoses, prescribes or changes a treatment.
 * To use a real model later, replace this class: the rest of the service only needs analyse(...).
 */
@Component
public class DiagnosisEngine {

    /** text: readable rendering kept in the former "suggestedDiagnosis" field; completeness: NOT a probability. */
    public record Analysis(String text, double confidence, StructuredSuggestion structured) {
    }

    public Analysis analyse(ResultSnapshot current, List<ResultSnapshot> allResultsOfPatient, GlucoseWindow glucose) {
        StructuredSuggestion structured = SuggestionBuilder.build(current, allResultsOfPatient, glucose);
        return new Analysis(SuggestionBuilder.render(structured), SuggestionBuilder.completeness(current), structured);
    }
}
