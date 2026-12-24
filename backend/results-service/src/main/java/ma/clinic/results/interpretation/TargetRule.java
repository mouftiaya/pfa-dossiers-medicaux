package ma.clinic.results.interpretation;

import java.time.LocalDate;

/**
 * General therapeutic target taken from a documented guideline, for a clinical context
 * (diabetes type / age / sex / pregnancy). null condition = any. Canonical unit of the parameter.
 * The critical limits are optional: when null the catalogue's critical limits apply.
 * diabetesType: TYPE_1 / TYPE_2 / GESTATIONAL / OTHER (that exact type), {@link #ANY_DIABETES} (any recorded type,
 * but not an unknown one), or null (no condition).
 */
public record TargetRule(Long id, String diabetesType, Integer ageMin, Integer ageMax, Sex sex, Boolean pregnant,
                         Double min, Double max, Double criticalLow, Double criticalHigh,
                         String source, String version, boolean clinicianReviewed,
                         LocalDate effectiveFrom, LocalDate effectiveTo, String note) {

    public static final String ANY_DIABETES = "ANY_DIABETES";
}
