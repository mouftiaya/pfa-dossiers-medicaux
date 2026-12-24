package ma.clinic.results.interpretation;

import java.util.List;

/**
 * One value to interpret.
 *
 * @param value value in the canonical unit of the parameter (null if not a number)
 * @param enteredValue / enteredUnit what was written on the paper or typed (may be null for old rows)
 * @param unitSupported false when the entered unit is not usable for this parameter
 * @param labRefMin / labRefMax reference interval printed by the laboratory, converted to the canonical unit
 * @param extracted true when the value was read from a document (OCR / text extraction)
 * @param extractionNotes what was uncertain during the extraction (missing unit, unreadable range...)
 */
public record Measurement(Double value, Double enteredValue, String enteredUnit, boolean unitSupported,
                          Double labRefMin, Double labRefMax, String labRefText,
                          boolean extracted, List<String> extractionNotes) {

    /** A value typed by a person in the canonical unit, no laboratory interval. */
    public static Measurement typed(Double value) {
        return new Measurement(value, value, null, true, null, null, null, false, List.of());
    }
}
