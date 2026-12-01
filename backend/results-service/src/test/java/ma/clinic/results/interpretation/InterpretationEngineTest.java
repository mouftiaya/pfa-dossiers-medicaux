package ma.clinic.results.interpretation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import ma.clinic.results.model.ValueFlag;
import org.junit.jupiter.api.Test;

/**
 * The rules below are TEST DATA written for these tests (they mirror the seeded guideline rules but are not the
 * source of truth): the engine must give the right answer whatever the configured numbers are.
 */
class InterpretationEngineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 20);

    // ---- glycemia, g/L ----
    private static final ParameterLimits GLYCEMIA = new ParameterLimits("GLYCEMIA", "Glycémie à jeun", "g/L",
            List.of("g/L", "mg/dL", "mmol/L"), 0.10, 10.0, 0.50, 3.00, 0.70, 1.10);
    private static final List<ReferenceRule> GLYCEMIA_REF = List.of(
            new ReferenceRule(1L, null, 18, null, null, 0.70, 1.10, "Adulte", "Source test", "v1", false, null, null));
    private static final List<TargetRule> GLYCEMIA_TARGETS = List.of(
            // adults, not pregnant, any diabetes type
            new TargetRule(1L, null, 18, null, null, false, 0.80, 1.30, null, null, "ADA (test)", "v1", false, null, null, null),
            // pregnancy, fasting
            new TargetRule(2L, null, null, null, null, true, null, 0.95, null, null, "ADA grossesse (test)", "v1", false, null, null, null));

    // ---- HbA1c, % ----
    private static final ParameterLimits HBA1C = new ParameterLimits("HBA1C", "HbA1c", "%",
            List.of("%", "mmol/mol"), 2.0, 20.0, null, 14.0, 4.0, 5.6);
    private static final List<ReferenceRule> HBA1C_REF = List.of(
            new ReferenceRule(10L, null, 18, null, null, 4.0, 5.6, "Adulte", "Source test", "v1", false, null, null));
    private static final List<TargetRule> HBA1C_TARGETS = List.of(
            new TargetRule(10L, null, 18, 64, null, false, null, 7.0, null, null, "ADA (test)", "v1", false, null, null, null),
            new TargetRule(11L, null, null, null, null, true, null, 6.0, null, null, "ADA grossesse (test)", "v1", false, null, null, null),
            // a rule only for type 1 young adults, more specific: proves the most specific rule wins
            new TargetRule(12L, "TYPE_1", 18, 25, null, false, null, 6.5, null, null, "Règle test", "v1", false, null, null, null));

    // ---- creatinine (not a diabetes parameter): reference by sex, no clinical target ----
    private static final ParameterLimits CREATININE = new ParameterLimits("CREATININE", "Créatinine", "mg/L",
            List.of("mg/L", "mg/dL", "umol/L"), 1.0, 150.0, null, 50.0, 6.0, 13.0);
    private static final List<ReferenceRule> CREATININE_REF = List.of(
            new ReferenceRule(20L, Sex.M, 18, null, null, 7.4, 13.5, "Homme adulte", "Mayo (test)", "v1", false, null, null),
            new ReferenceRule(21L, Sex.F, 18, null, null, 5.9, 10.4, "Femme adulte", "Mayo (test)", "v1", false, null, null));

    private static PatientContext woman(int age, String type) {
        return new PatientContext(TODAY.minusYears(age).minusDays(10), Sex.F, type, Boolean.FALSE, true);
    }

    private static PatientContext man(int age, String type) {
        return new PatientContext(TODAY.minusYears(age).minusDays(10), Sex.M, type, null, true);
    }

    private static Interpretation glycemia(double value, PatientContext ctx) {
        return InterpretationEngine.interpret(Measurement.typed(value), GLYCEMIA, ctx, TODAY,
                GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
    }

    private static Interpretation hba1c(double value, PatientContext ctx) {
        return InterpretationEngine.interpret(Measurement.typed(value), HBA1C, ctx, TODAY,
                HBA1C_REF, HBA1C_TARGETS, List.of());
    }

    // 1. outside the healthy reference range but within the clinical target (Example A)
    @Test
    void fastingGlucose1_15_isOutsideReferenceButWithinTargetForAdultWithType1() {
        Interpretation i = glycemia(1.15, woman(22, "TYPE_1"));
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.status());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.referenceStatus());
        assertEquals(Side.HIGH, i.referenceSide());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.targetStatus());
        assertFalse(i.critical());
        assertNull(i.technicalStatus());
        assertEquals(ValueFlag.NORMAL, i.flag(), "the older API must not see this as abnormal");
        assertEquals("GUIDELINE", i.target().origin());
        assertEquals("ADA (test)", i.target().source());
    }

    // Example B
    @Test
    void hba1c6_8_isWithinTheAdultGoal() {
        Interpretation i = hba1c(6.8, woman(40, "TYPE_2"));
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.status());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.referenceStatus());
    }

    // 2. within the laboratory reference range
    @Test
    void valueInsideTheReferenceRangeAndTarget() {
        Interpretation i = glycemia(0.90, man(40, "TYPE_2"));
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.status());
        assertEquals(ResultStatus.WITHIN_REFERENCE_RANGE, i.referenceStatus());
        assertNull(i.referenceSide());
    }

    // 3. outside both intervals
    @Test
    void valueOutsideBothIntervals() {
        Interpretation i = glycemia(1.80, man(40, "TYPE_2"));
        assertEquals(ResultStatus.OUTSIDE_CLINICAL_TARGET, i.status());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.referenceStatus());
        assertEquals(Side.HIGH, i.targetSide());
        assertEquals(ValueFlag.HIGH, i.flag());
        assertFalse(i.critical());
    }

    // 4. critical value, and Example C (4.5 g/L is possible, not invalid)
    @Test
    void extremeGlucose4_5_isCriticalAndNeedsVerificationButIsNotRejected() {
        Interpretation i = glycemia(4.5, woman(22, "TYPE_1"));
        assertEquals(ResultStatus.CRITICAL_VALUE, i.status());
        assertTrue(i.critical());
        assertEquals(Side.HIGH, i.criticalSide());
        assertTrue(i.requiresVerification());
        assertNull(i.technicalStatus(), "a critical value is not a technical error");
        assertEquals(ValueFlag.CRITICAL_HIGH, i.flag());
        assertEquals("CATALOGUE", i.criticalLimits().origin());
    }

    @Test
    void criticalLowIsDetectedToo() {
        Interpretation i = glycemia(0.45, woman(22, "TYPE_1"));
        assertEquals(ResultStatus.CRITICAL_VALUE, i.status());
        assertEquals(Side.LOW, i.criticalSide());
        assertEquals(ValueFlag.CRITICAL_LOW, i.flag());
    }

    // 5. impossible or malformed values
    @Test
    void impossibleValueIsInvalidFormat() {
        Interpretation i = glycemia(1000, woman(22, "TYPE_1"));
        assertEquals(ResultStatus.INVALID_FORMAT, i.status());
        assertEquals(ResultStatus.INVALID_FORMAT, i.technicalStatus());
        assertFalse(i.critical());
        assertNull(i.referenceStatus());
        assertEquals(ValueFlag.INVALID, i.flag());
    }

    @Test
    void notANumberOrNegativeIsInvalidFormat() {
        for (Double bad : new Double[] {null, Double.NaN, Double.POSITIVE_INFINITY, -1.0}) {
            Interpretation i = InterpretationEngine.interpret(
                    new Measurement(bad, bad, null, true, null, null, null, false, List.of()),
                    GLYCEMIA, woman(22, "TYPE_1"), TODAY, GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
            assertEquals(ResultStatus.INVALID_FORMAT, i.status(), "value " + bad);
        }
    }

    // 6. unit mismatch
    @Test
    void unsupportedUnitIsAMismatch() {
        Interpretation i = InterpretationEngine.interpret(
                new Measurement(1.1, 1.1, "mEq/L", false, null, null, null, true, List.of()),
                GLYCEMIA, woman(22, "TYPE_1"), TODAY, GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
        assertEquals(ResultStatus.UNIT_MISMATCH, i.status());
        assertTrue(i.messages().get(0).contains("mEq/L"));
    }

    // 7. personalised target wins over the general one
    @Test
    void individualTargetTakesPrecedenceOverTheGeneralTarget() {
        IndividualTarget mine = new IndividualTarget(1L, 0.90, 1.20, null, null, "Objectif serré", "Dr Test", null, null);
        Interpretation inGeneral = InterpretationEngine.interpret(Measurement.typed(1.25), GLYCEMIA,
                woman(22, "TYPE_1"), TODAY, GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of(mine));
        assertEquals(ResultStatus.OUTSIDE_CLINICAL_TARGET, inGeneral.status(), "1.25 is inside 0.80-1.30 but outside 0.90-1.20");
        assertEquals("INDIVIDUAL", inGeneral.target().origin());
        assertEquals(Side.HIGH, inGeneral.targetSide());
        Interpretation inside = InterpretationEngine.interpret(Measurement.typed(1.00), GLYCEMIA,
                woman(22, "TYPE_1"), TODAY, GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of(mine));
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, inside.status());
    }

    @Test
    void individualTargetAppliesEvenWhenNoGeneralRuleDoes() {
        IndividualTarget mine = new IndividualTarget(1L, null, 8.0, null, null, "Patient âgé fragile", "Dr Test", null, null);
        Interpretation i = InterpretationEngine.interpret(Measurement.typed(7.6), HBA1C,
                man(78, "TYPE_2"), TODAY, HBA1C_REF, HBA1C_TARGETS, List.of(mine));
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.status());
    }

    @Test
    void individualCriticalLimitsOverrideTheCatalogue() {
        IndividualTarget mine = new IndividualTarget(1L, 0.9, 1.3, null, 2.0, "x", "Dr Test", null, null);
        Interpretation i = InterpretationEngine.interpret(Measurement.typed(2.4), GLYCEMIA,
                woman(22, "TYPE_1"), TODAY, GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of(mine));
        assertEquals(ResultStatus.CRITICAL_VALUE, i.status(), "2.4 is below the catalogue critical limit (3.0) but above the doctor's (2.0)");
        assertEquals("MIXED", i.criticalLimits().origin());
    }

    @Test
    void individualTargetNotYetInForceIsIgnored() {
        IndividualTarget future = new IndividualTarget(1L, 0.9, 1.0, null, null, "x", "Dr", TODAY.plusDays(30), null);
        Interpretation i = InterpretationEngine.interpret(Measurement.typed(1.25), GLYCEMIA,
                woman(22, "TYPE_1"), TODAY, GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of(future));
        assertEquals("GUIDELINE", i.target().origin());
    }

    // 8. no applicable clinical target: nothing is invented, the reference interval is used
    @Test
    void noTargetForAnOlderPatientFallsBackToTheReferenceInterval() {
        Interpretation i = hba1c(7.4, man(72, "TYPE_2"));
        assertEquals(ResultStatus.NO_APPLICABLE_TARGET, i.targetStatus());
        assertNull(i.target());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.status());
        assertTrue(i.messages().stream().anyMatch(m -> m.contains("Aucune cible")));
    }

    @Test
    void parameterWithoutAnyDiabetesTargetUsesTheLaboratoryReference() {
        Interpretation i = InterpretationEngine.interpret(Measurement.typed(8.0), CREATININE,
                woman(30, "TYPE_1"), TODAY, CREATININE_REF, List.of(), List.of());
        assertEquals(ResultStatus.NO_APPLICABLE_TARGET, i.targetStatus());
        assertEquals(ResultStatus.WITHIN_REFERENCE_RANGE, i.status());
        assertEquals("Femme adulte", i.reference().label());
    }

    @Test
    void referenceIntervalDependsOnSexWhereClinicallyRelevant() {
        Interpretation woman = InterpretationEngine.interpret(Measurement.typed(11.0), CREATININE,
                woman(30, "TYPE_1"), TODAY, CREATININE_REF, List.of(), List.of());
        Interpretation man = InterpretationEngine.interpret(Measurement.typed(11.0), CREATININE,
                man(30, "TYPE_1"), TODAY, CREATININE_REF, List.of(), List.of());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, woman.status());
        assertEquals(ResultStatus.WITHIN_REFERENCE_RANGE, man.status());
    }

    @Test
    void unknownPregnancyOfAWomanNeverSelectsAPregnancyDependentTarget() {
        PatientContext unknown = new PatientContext(TODAY.minusYears(22), Sex.F, "TYPE_1", null, true);
        Interpretation i = hba1c(6.5, unknown);
        assertEquals(ResultStatus.NO_APPLICABLE_TARGET, i.targetStatus());
        assertTrue(i.messages().stream().anyMatch(m -> m.contains("statut de grossesse")));
    }

    @Test
    void patientFileUnavailableDoesNotInventATarget() {
        Interpretation i = hba1c(6.5, PatientContext.unavailable());
        assertEquals(ResultStatus.NO_APPLICABLE_TARGET, i.targetStatus());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.status());
        assertEquals("CATALOGUE_GENERAL", i.reference().origin());
        assertTrue(i.messages().stream().anyMatch(m -> m.contains("indisponible")));
    }

    // 9. different diabetes types
    @Test
    void theMostSpecificRuleWinsForTheDiabetesType() {
        Interpretation type1 = hba1c(6.8, man(22, "TYPE_1"));      // rule 12 (type 1, 18-25): < 6.5
        Interpretation type2 = hba1c(6.8, man(22, "TYPE_2"));      // rule 10 (any type, 18-64): < 7.0
        assertEquals(ResultStatus.OUTSIDE_CLINICAL_TARGET, type1.status());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, type2.status());
        assertEquals(6.5, type1.target().max());
        assertEquals(7.0, type2.target().max());
    }

    @Test
    void aRuleRequiringADiabetesTypeDoesNotMatchAnUnknownType() {
        Interpretation i = hba1c(6.8, man(22, null));
        assertEquals(7.0, i.target().max(), "falls back to the any-type rule");
    }

    // 10. age groups and pregnancy
    @Test
    void childHasNoGeneralTargetInTheseRules() {
        Interpretation child = hba1c(6.8, man(12, "TYPE_1"));
        assertEquals(ResultStatus.NO_APPLICABLE_TARGET, child.targetStatus());
        assertNull(child.reference(), "the adult reference interval is not applied to a child");
    }

    @Test
    void adultAndSeniorAreTreatedDifferently() {
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, hba1c(6.9, man(50, "TYPE_2")).status());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, hba1c(6.9, man(70, "TYPE_2")).status());
    }

    @Test
    void pregnancyUsesItsOwnTarget() {
        PatientContext pregnant = new PatientContext(TODAY.minusYears(30), Sex.F, "TYPE_1", Boolean.TRUE, true);
        Interpretation i = hba1c(6.5, pregnant);
        assertEquals(ResultStatus.OUTSIDE_CLINICAL_TARGET, i.status());
        assertEquals(6.0, i.target().max());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, hba1c(6.5, woman(30, "TYPE_1")).status());
    }

    @Test
    void ageIsComputedOnTheResultDateNotToday() {
        PatientContext ctx = new PatientContext(LocalDate.of(2008, 12, 1), Sex.M, "TYPE_1", null, true);
        // 17 years old on 2026-11-20 ; the day after the 18th birthday the adult rule applies
        assertEquals(ResultStatus.NO_APPLICABLE_TARGET, InterpretationEngine.interpret(Measurement.typed(6.8), HBA1C, ctx,
                LocalDate.of(2026, 11, 20), HBA1C_REF, HBA1C_TARGETS, List.of()).targetStatus());
        assertNotNull(InterpretationEngine.interpret(Measurement.typed(6.8), HBA1C, ctx,
                LocalDate.of(2026, 12, 2), HBA1C_REF, HBA1C_TARGETS, List.of()).target());
    }

    // 11. OCR-extracted results and the original laboratory interval
    @Test
    void laboratoryIntervalPrintedOnThePaperIsPreservedAndUsed() {
        Measurement m = new Measurement(1.15, 1.15, "g/L", true, 0.74, 1.06, "0,74 - 1,06", true, List.of());
        Interpretation i = InterpretationEngine.interpret(m, GLYCEMIA, woman(22, "TYPE_1"), TODAY,
                GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
        assertEquals("LAB_REPORT", i.reference().origin());
        assertEquals(0.74, i.reference().min());
        assertEquals(1.06, i.reference().max());
        assertEquals("0,74 - 1,06", i.reference().label());
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.referenceStatus());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.status(), "extraction does not change the clinical target");
        assertEquals(0.80, i.target().min());
    }

    @Test
    void uncertainExtractionRequiresVerification() {
        Measurement m = new Measurement(1.15, 1.15, null, true, null, null, null, true,
                List.of("Unité non trouvée sur le document : valeur supposée en g/L."));
        Interpretation i = InterpretationEngine.interpret(m, GLYCEMIA, woman(22, "TYPE_1"), TODAY,
                GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
        assertEquals(ResultStatus.REQUIRES_VERIFICATION, i.status());
        assertTrue(i.requiresVerification());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.targetStatus(), "the other facets are still computed");
    }

    @Test
    void extractedValueWithoutDoubtIsNotFlaggedForVerification() {
        Measurement m = new Measurement(1.15, 1.15, "g/L", true, null, null, null, true, List.of());
        Interpretation i = InterpretationEngine.interpret(m, GLYCEMIA, woman(22, "TYPE_1"), TODAY,
                GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
        assertFalse(i.requiresVerification());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.status());
    }

    @Test
    void incoherentLaboratoryIntervalIsIgnoredAndFlagged() {
        Measurement m = new Measurement(1.0, 1.0, "g/L", true, 1.1, 0.7, "1,1 - 0,7", true, List.of());
        Interpretation i = InterpretationEngine.interpret(m, GLYCEMIA, woman(22, "TYPE_1"), TODAY,
                GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
        assertEquals("CATALOGUE", i.reference().origin());
        assertEquals(ResultStatus.REQUIRES_VERIFICATION, i.status());
    }

    @Test
    void criticalHasPriorityOverVerificationAndOverTheTarget() {
        Measurement m = new Measurement(3.4, 3.4, null, true, null, null, null, true, List.of("Unité manquante."));
        Interpretation i = InterpretationEngine.interpret(m, GLYCEMIA, woman(22, "TYPE_1"), TODAY,
                GLYCEMIA_REF, GLYCEMIA_TARGETS, List.of());
        assertEquals(ResultStatus.CRITICAL_VALUE, i.status());
        assertTrue(i.requiresVerification());
    }

    @Test
    void anyDiabetesRuleNeedsARecordedTypeAndAnExactTypeRuleBeatsIt() {
        List<TargetRule> rules = List.of(
                new TargetRule(1L, TargetRule.ANY_DIABETES, 18, 64, null, false, null, 7.0, null, null, "ADA (test)", "v1", false, null, null, null),
                new TargetRule(2L, "TYPE_1", 18, null, null, false, null, 6.5, null, null, "Règle test", "v1", false, null, null, null));
        assertNull(InterpretationEngine.interpret(Measurement.typed(6.8), HBA1C, man(30, null), TODAY,
                HBA1C_REF, rules, List.of()).target(), "unknown diabetes type: no diabetes target");
        assertEquals(7.0, InterpretationEngine.interpret(Measurement.typed(6.8), HBA1C, man(30, "TYPE_2"), TODAY,
                HBA1C_REF, rules, List.of()).target().max());
        assertEquals(6.5, InterpretationEngine.interpret(Measurement.typed(6.8), HBA1C, man(30, "TYPE_1"), TODAY,
                HBA1C_REF, rules, List.of()).target().max());
    }

    // A diabetes diagnosis never widens the reference interval of a parameter that has no diabetes target

    @Test
    void diabetesTypeDoesNotWidenTheReferenceOfCreatinine() {
        for (String type : new String[] {"TYPE_1", "TYPE_2", "GESTATIONAL", null}) {
            Interpretation i = InterpretationEngine.interpret(Measurement.typed(11.0), CREATININE,
                    woman(40, type), TODAY, CREATININE_REF, List.of(), List.of());
            assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.status(), "type " + type);
            assertEquals(Side.HIGH, i.referenceSide());
            assertNull(i.target());
            assertFalse(i.critical());
            assertNull(i.technicalStatus());
            assertEquals(ValueFlag.HIGH, i.flag());
        }
    }

    @Test
    void parameterWithoutTargetRulesDoesNotClaimThatPatientInformationIsMissing() {
        // creatinine has no diabetes target at all: nothing is "missing" from the patient file
        Interpretation i = InterpretationEngine.interpret(Measurement.typed(8.0), CREATININE,
                PatientContext.unavailable(), TODAY, CREATININE_REF, List.of(), List.of());
        assertTrue(i.messages().stream().noneMatch(m -> m.contains("Aucune cible") || m.contains("indisponible")));
    }

    @Test
    void healthyReferenceOfGlycemiaIsNotAnErrorForAPatientWithDiabetes() {
        // 1.15 g/L: above the healthy interval (0.70-1.10), inside the adult target (0.80-1.30): no error, no alert
        Interpretation i = glycemia(1.15, man(30, "TYPE_1"));
        assertEquals(ResultStatus.OUTSIDE_REFERENCE_RANGE, i.referenceStatus());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.targetStatus());
        assertEquals(ResultStatus.WITHIN_CLINICAL_TARGET, i.status());
        assertNull(i.technicalStatus());
        assertFalse(i.critical());
        assertFalse(i.requiresVerification());
        assertEquals(ValueFlag.NORMAL, i.flag());
    }
}
