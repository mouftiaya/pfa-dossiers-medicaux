package ma.clinic.ai.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import ma.clinic.ai.client.ResultsClient.IntervalSnapshot;
import ma.clinic.ai.client.ResultsClient.InterpretationSnapshot;
import ma.clinic.ai.client.ResultsClient.ParameterSnapshot;
import ma.clinic.ai.client.ResultsClient.PatientContextSnapshot;
import ma.clinic.ai.client.ResultsClient.ResultSnapshot;
import ma.clinic.ai.client.ResultsClient.ValueSnapshot;
import ma.clinic.ai.dto.AiDtos.StructuredSuggestion;
import ma.clinic.ai.glucose.GlucoseWindow;
import org.junit.jupiter.api.Test;

class SuggestionBuilderTest {

    private static final PatientContextSnapshot CONTEXT = new PatientContextSnapshot(58, "M", "TYPE_2", null, true);

    private static ParameterSnapshot param(String code, String label, String unit) {
        return new ParameterSnapshot(1L, code, label, unit, null, null);
    }

    private static ValueSnapshot value(String code, String label, String unit, double v, String flag,
                                       InterpretationSnapshot i) {
        return new ValueSnapshot(param(code, label, unit), v, flag, i);
    }

    private static InterpretationSnapshot targetOutside(String side, double min, double max) {
        return new InterpretationSnapshot("OUTSIDE_CLINICAL_TARGET", null, "OUTSIDE_REFERENCE_RANGE", side,
                "OUTSIDE_CLINICAL_TARGET", side, false, null, false, List.of(), new IntervalSnapshot(4.0, 5.6, true),
                new IntervalSnapshot(min, max, true));
    }

    private static InterpretationSnapshot referenceOnly(String status, String side) {
        return new InterpretationSnapshot(status, null, status, side, "NO_APPLICABLE_TARGET", null, false, null, false,
                List.of(), new IntervalSnapshot(6.0, 13.0, true), null);
    }

    private static ResultSnapshot result(long id, LocalDate date, String status, ValueSnapshot... values) {
        return new ResultSnapshot(id, 5L, null, date, status, List.of(values), CONTEXT);
    }

    @Test
    void usesTheTherapeuticTargetWhenOneApplies() {
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 8.4, "HIGH", targetOutside("HIGH", 0.0, 7.0)));
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), null);
        assertEquals(1, s.abnormalValues().size());
        assertTrue(s.findings().get(0).contains("objectif thérapeutique"));
        assertTrue(s.findings().get(0).contains("supérieur"));
    }

    @Test
    void outsideReferenceButInsideTargetIsNotAbnormal() {
        InterpretationSnapshot inTarget = new InterpretationSnapshot("WITHIN_CLINICAL_TARGET", null,
                "OUTSIDE_REFERENCE_RANGE", "HIGH", "WITHIN_CLINICAL_TARGET", null, false, null, false, List.of(),
                new IntervalSnapshot(0.7, 1.1, true), new IntervalSnapshot(0.8, 1.3, true));
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("GLYCEMIA", "Glycémie à jeun", "g/L", 1.2, "NORMAL", inTarget));
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), null);
        assertTrue(s.abnormalValues().isEmpty());
        assertTrue(s.findings().get(0).contains("hors de l'intervalle de référence mais dans l'objectif"));
    }

    @Test
    void creatinineIsJudgedOnItsReferenceNotOnADiabetesRule() {
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("CREATININE", "Créatinine", "mg/L", 15.0, "HIGH", referenceOnly("OUTSIDE_REFERENCE_RANGE", "HIGH")));
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), null);
        assertEquals(1, s.abnormalValues().size());
        assertTrue(s.findings().get(0).contains("intervalle de référence"));
        assertFalse(s.findings().get(0).contains("objectif thérapeutique"));
    }

    @Test
    void criticalValueProducesAWarningAndAQuestion() {
        InterpretationSnapshot critical = new InterpretationSnapshot("CRITICAL_VALUE", null, "OUTSIDE_REFERENCE_RANGE",
                "LOW", "NO_APPLICABLE_TARGET", null, true, "LOW", true, List.of("Valeur critique (basse)"),
                new IntervalSnapshot(3.5, 5.0, true), null);
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("POTASSIUM", "Potassium", "mmol/L", 2.1, "CRITICAL_LOW", critical));
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), null);
        assertTrue(s.warnings().stream().anyMatch(w -> w.contains("Valeur critique") && w.contains("Potassium")));
        assertTrue(s.questionsForDoctor().stream().anyMatch(q -> q.contains("confirmée")));
        assertTrue(s.summary().contains("1 valeur(s) critique(s)"));
    }

    @Test
    void alwaysStatesThatItIsNeitherADiagnosisNorAPrescription() {
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("LDL", "LDL-cholestérol", "g/L", 1.9, "HIGH", referenceOnly("OUTSIDE_REFERENCE_RANGE", "HIGH")));
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), null);
        assertTrue(s.warnings().get(0).contains("ni un diagnostic ni une prescription"));
        String text = SuggestionBuilder.render(s).toLowerCase();
        assertFalse(text.contains("prescrire"));
    }

    @Test
    void invalidValueIsNeverInterpreted() {
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 99.0, "INVALID", null));
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), null);
        assertTrue(s.abnormalValues().isEmpty());
        assertTrue(s.limitations().stream().anyMatch(l -> l.contains("non interprétée")));
        assertTrue(s.summary().startsWith("Aucune valeur interprétable"));
    }

    @Test
    void trendIsImprovingWhenTheValueMovesTowardsTheTarget() {
        ResultSnapshot previous = result(1, LocalDate.of(2026, 9, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 8.4, "HIGH", targetOutside("HIGH", 0.0, 7.0)));
        ResultSnapshot current = result(2, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 7.6, "HIGH", targetOutside("HIGH", 0.0, 7.0)));
        StructuredSuggestion s = SuggestionBuilder.build(current, List.of(previous, current), null);
        assertEquals(1, s.trends().size());
        assertTrue(s.trends().get(0).contains("amélioration"));
    }

    @Test
    void trendIsWorseningWhenTheValueMovesAway() {
        ResultSnapshot previous = result(1, LocalDate.of(2026, 9, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 7.2, "HIGH", targetOutside("HIGH", 0.0, 7.0)));
        ResultSnapshot current = result(2, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 8.4, "HIGH", targetOutside("HIGH", 0.0, 7.0)));
        StructuredSuggestion s = SuggestionBuilder.build(current, List.of(previous), null);
        assertTrue(s.trends().get(0).contains("aggravation"));
    }

    @Test
    void onlyEarlierValidatedResultsAreCompared() {
        ResultSnapshot pending = result(1, LocalDate.of(2026, 9, 1), "PENDING_REVIEW",
                value("HBA1C", "HbA1c", "%", 9.9, "HIGH", targetOutside("HIGH", 0.0, 7.0)));
        ResultSnapshot later = result(3, LocalDate.of(2027, 1, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 6.5, "NORMAL", null));
        ResultSnapshot current = result(2, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 7.6, "HIGH", targetOutside("HIGH", 0.0, 7.0)));
        StructuredSuggestion s = SuggestionBuilder.build(current, List.of(pending, later), null);
        assertTrue(s.trends().isEmpty());
        assertTrue(s.limitations().stream().anyMatch(l -> l.contains("Aucun résultat validé antérieur")));
    }

    @Test
    void missingPatientContextAndGlucoseAreReportedNotInvented() {
        ResultSnapshot r = new ResultSnapshot(1L, 5L, null, LocalDate.of(2026, 12, 1), "VALIDATED",
                List.of(value("LDL", "LDL-cholestérol", "g/L", 1.9, "HIGH", null)), null);
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), null);
        assertTrue(s.missingInformation().stream().anyMatch(m -> m.contains("Informations du patient indisponibles")));
        assertTrue(s.missingInformation().stream().anyMatch(m -> m.contains("Suivi glycémique")));
    }

    @Test
    void glucoseContextUsesOnlyAggregatedPercentagesOfEvaluableWeeks() {
        GlucoseWindow window = new GlucoseWindow(5L, 42, LocalDate.of(2026, 10, 20), LocalDate.of(2026, 12, 1), 60, 30,
                null, null, null, null, 0, 0,
                List.of(new GlucoseWindow.Week(LocalDate.of(2026, 11, 2), 10, null, 60.0, 0.0),
                        new GlucoseWindow.Week(LocalDate.of(2026, 11, 9), 12, null, 40.0, 10.0),
                        new GlucoseWindow.Week(LocalDate.of(2026, 11, 16), 2, null, 100.0, 0.0))); // too few readings
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("LDL", "LDL-cholestérol", "g/L", 1.9, "HIGH", referenceOnly("OUTSIDE_REFERENCE_RANGE", "HIGH")));
        StructuredSuggestion s = SuggestionBuilder.build(r, List.of(), window);
        String line = s.findings().stream().filter(f -> f.startsWith("Suivi glycémique")).findFirst().orElseThrow();
        assertTrue(line.contains("2 semaine(s)"));
        assertTrue(line.contains("50 %")); // (60 + 40) / 2
    }

    @Test
    void completenessKeepsTheFormerWeighting() {
        ResultSnapshot r = result(1, LocalDate.of(2026, 12, 1), "VALIDATED",
                value("HBA1C", "HbA1c", "%", 7.0, "NORMAL", null),
                value("GLYCEMIA", "Glycémie", "g/L", 1.0, "NORMAL", null),
                value("LDL", "LDL", "g/L", 1.0, "NORMAL", null));
        assertEquals(1.0, SuggestionBuilder.completeness(r), 1e-9);
    }
}
