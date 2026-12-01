package ma.clinic.results.interpretation;

import java.util.List;

import ma.clinic.results.model.ValueFlag;

/**
 * Result of the interpretation of one value. The four notions are kept apart:
 * reference interval (healthy population), therapeutic target (this patient), critical limits, technical validity.
 *
 * @param status          primary status, chosen by priority: INVALID_FORMAT / UNIT_MISMATCH, CRITICAL_VALUE,
 *                        REQUIRES_VERIFICATION, then the clinical target, then the reference interval
 * @param technicalStatus INVALID_FORMAT or UNIT_MISMATCH, null when the value is technically usable
 * @param referenceStatus WITHIN_REFERENCE_RANGE / OUTSIDE_REFERENCE_RANGE, null when no reference interval is known
 * @param targetStatus    WITHIN_CLINICAL_TARGET / OUTSIDE_CLINICAL_TARGET / NO_APPLICABLE_TARGET
 * @param critical        true when a critical threshold is crossed (never mixed up with a technical error)
 * @param flag            compatibility flag for the older API (ai-service, graphs): follows the clinical target when
 *                        there is one, otherwise the reference interval
 */
public record Interpretation(ResultStatus status, ResultStatus technicalStatus,
                             ResultStatus referenceStatus, Side referenceSide,
                             ResultStatus targetStatus, Side targetSide,
                             boolean critical, Side criticalSide,
                             boolean requiresVerification, List<String> messages,
                             Interval reference, Interval target, Interval criticalLimits,
                             ValueFlag flag) {
}
