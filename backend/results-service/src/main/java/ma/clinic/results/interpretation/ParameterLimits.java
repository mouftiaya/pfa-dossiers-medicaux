package ma.clinic.results.interpretation;

import java.util.List;

/**
 * Technical data of the catalogue entry, in the canonical unit.
 * validMin / validMax = physiologically IMPOSSIBLE outside; criticalLow / criticalHigh = default critical thresholds.
 * legacyRefMin / legacyRefMax = the single adult interval of the first version of the catalogue; it is only used when
 * the patient context is unavailable (age unknown) and no other reference applies.
 */
public record ParameterLimits(String code, String label, String unit, List<String> supportedUnits,
                              Double validMin, Double validMax, Double criticalLow, Double criticalHigh,
                              Double legacyRefMin, Double legacyRefMax) {
}
