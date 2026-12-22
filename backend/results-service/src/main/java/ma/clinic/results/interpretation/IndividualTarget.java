package ma.clinic.results.interpretation;

import java.time.LocalDate;

/** Target set by the diabetologist for ONE patient and ONE parameter. Always wins over the general rules. */
public record IndividualTarget(Long id, Double min, Double max, Double criticalLow, Double criticalHigh,
                               String note, String setBy, LocalDate effectiveFrom, LocalDate effectiveTo) {
}
