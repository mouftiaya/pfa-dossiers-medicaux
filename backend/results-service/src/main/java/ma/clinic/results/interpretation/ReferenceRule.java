package ma.clinic.results.interpretation;

import java.time.LocalDate;

/**
 * Biological reference interval of a parameter for a population (sex / age / pregnancy). null condition = any.
 * Always expressed in the canonical unit of the parameter.
 */
public record ReferenceRule(Long id, Sex sex, Integer ageMin, Integer ageMax, Boolean pregnant,
                            Double min, Double max, String population, String source, String version,
                            boolean clinicianReviewed, LocalDate effectiveFrom, LocalDate effectiveTo) {
}
