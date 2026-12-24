package ma.clinic.results.interpretation;

import java.util.List;
import java.util.Locale;

/**
 * Unit handling. Every parameter has one canonical unit (the catalogue unit); other units are described by an exact
 * conversion  canonical = entered * factor + offset  (molar masses, 1 mg/dL = 10 mg/L, NGSP/IFCC master equation).
 * An unknown unit is never guessed: it is reported as UNIT_MISMATCH.
 */
public final class Units {

    /** @param unit as written (e.g. "µmol/L") */
    public record UnitDef(String unit, double factorToBase, double offsetToBase) {
        public double toBase(double value) {
            return value * factorToBase + offsetToBase;
        }
    }

    private Units() {
    }

    /** "G/L " -> "g/l", "µmol/L" and "μmol/L" -> "umol/l", "mg / dl" -> "mg/dl". */
    public static String normalize(String unit) {
        if (unit == null) {
            return "";
        }
        return unit.trim().toLowerCase(Locale.ROOT)
                .replace('µ', 'u').replace('μ', 'u')
                .replaceAll("\\s+", "");
    }

    /** The definition for this unit, or null when the unit is not supported (null / blank unit = canonical unit). */
    public static UnitDef find(List<UnitDef> defs, String canonicalUnit, String entered) {
        if (entered == null || entered.isBlank() || normalize(entered).equals(normalize(canonicalUnit))) {
            return new UnitDef(canonicalUnit, 1.0, 0.0);
        }
        String wanted = normalize(entered);
        return defs.stream().filter(d -> normalize(d.unit()).equals(wanted)).findFirst().orElse(null);
    }

    /** Rounds a converted number to a sensible precision (6 significant digits) to hide floating-point noise. */
    public static double clean(double v) {
        if (v == 0 || Double.isNaN(v) || Double.isInfinite(v)) {
            return v;
        }
        return new java.math.BigDecimal(v).round(new java.math.MathContext(6)).doubleValue();
    }
}
