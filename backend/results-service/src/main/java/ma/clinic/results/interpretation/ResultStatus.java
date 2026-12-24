package ma.clinic.results.interpretation;

/**
 * Classification of one lab value. Several facets of the same value can be true at once (a glucose of 1.15 g/L is
 * OUTSIDE_REFERENCE_RANGE for the healthy population and WITHIN_CLINICAL_TARGET for an adult with diabetes),
 * so the {@link Interpretation} carries one status per facet plus one "primary" status chosen by priority.
 */
public enum ResultStatus {
    /** Inside the laboratory / catalogue reference interval (healthy reference population). */
    WITHIN_REFERENCE_RANGE,
    /** Outside the reference interval. NOT an error and not necessarily abnormal for a patient with diabetes. */
    OUTSIDE_REFERENCE_RANGE,
    /** Inside the therapeutic target that applies to this patient. */
    WITHIN_CLINICAL_TARGET,
    /** Outside the therapeutic target that applies to this patient. */
    OUTSIDE_CLINICAL_TARGET,
    /** Crosses a configured critical threshold: urgent medical attention, separate from any technical error. */
    CRITICAL_VALUE,
    /** Possible value, but something must be checked by a person (critical value, uncertain extraction...). */
    REQUIRES_VERIFICATION,
    /** Not a number, negative or physiologically impossible: typing / extraction error. */
    INVALID_FORMAT,
    /** The unit written on the document is not supported for this parameter (or cannot be converted). */
    UNIT_MISMATCH,
    /** No clinical target applies to this patient (none is invented) and no reference interval is available. */
    NO_APPLICABLE_TARGET
}
