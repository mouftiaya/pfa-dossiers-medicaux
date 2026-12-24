package ma.clinic.results.interpretation;

/**
 * An interval shown next to a value, with where it comes from (traceability).
 *
 * @param origin LAB_REPORT | CATALOGUE | CATALOGUE_GENERAL for references; INDIVIDUAL | GUIDELINE for targets;
 *               INDIVIDUAL | GUIDELINE | CATALOGUE | MIXED for critical limits
 * @param label population / context the interval is meant for, or the doctor's note for an individual target
 * @param clinicianReviewed false = configured from a published source but not yet confirmed by the cabinet's doctor
 */
public record Interval(Double min, Double max, String origin, String label, String source, String version,
                       boolean clinicianReviewed) {
}
