package ma.clinic.results.extraction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;

import ma.clinic.results.extraction.ValueParser.Extracted;
import ma.clinic.results.model.AnalysisParameter;
import org.junit.jupiter.api.Test;

class ValueParserTest {

    private final ValueParser parser = new ValueParser();

    private static AnalysisParameter p(long id, String code, String label, String unit, String aliases) {
        AnalysisParameter p = new AnalysisParameter(code, label, unit, null, null, aliases);
        try {
            Field f = AnalysisParameter.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(p, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return p;
    }

    private final List<AnalysisParameter> catalogue = List.of(
            p(1, "GLYCEMIA", "Glycémie à jeun", "g/L", "glycemie a jeun;glycemie veineuse;glycemie;glucose"),
            p(2, "HBA1C", "HbA1c", "%", "hba1c;hb a1c;hemoglobine glyquee;hemoglobine a1c"),
            p(3, "CHOL_TOTAL", "Cholestérol total", "g/L", "cholesterol total;cholesterolemie totale;cholesterolemie"),
            p(4, "HDL", "HDL-cholestérol", "g/L", "hdl cholesterol;cholesterol hdl;hdl-c;hdl"),
            p(5, "CREATININE", "Créatinine", "mg/L", "creatinine;creatininemie"));

    private Extracted one(String text, long id) {
        Map<Long, Extracted> m = parser.parseDetailed(text, catalogue);
        return m.get(id);
    }

    @Test
    void valueUnitAndPrintedIntervalAreAllExtracted() {
        Extracted e = one("Glycémie à jeun        1.78 g/L        0.70 - 1.10      H", 1);
        assertEquals(1.78, e.value());
        assertEquals("g/l", e.unit());
        assertEquals(0.70, e.refMin());
        assertEquals(1.10, e.refMax());
        assertEquals("0.70 - 1.10", e.refText());
        assertTrue(e.notes().isEmpty());
    }

    @Test
    void commaDecimalsAndPercentUnit() {
        Extracted e = one("HbA1c   6,8 %   4,0 à 5,6", 2);
        assertEquals(6.8, e.value());
        assertEquals("%", e.unit());
        assertEquals(4.0, e.refMin());
        assertEquals(5.6, e.refMax());
    }

    @Test
    void upperAndLowerLimitsOnly() {
        Extracted total = one("Cholestérol total   1.92 g/L   < 2.00", 3);
        assertNull(total.refMin());
        assertEquals(2.00, total.refMax());
        Extracted hdl = one("HDL-cholestérol   0.55 g/L   > 0.40", 4);
        assertEquals(0.40, hdl.refMin());
        assertNull(hdl.refMax());
    }

    @Test
    void anotherUnitIsReportedAsPrintedNotGuessed() {
        Extracted e = one("Créatinine   80 µmol/L   53 - 97", 5);
        assertEquals(80.0, e.value());
        assertEquals("µmol/l", e.unit());
        assertEquals(53.0, e.refMin());
    }

    @Test
    void missingUnitIsAnUncertaintyAndAFlagLetterIsNotAUnit() {
        Extracted e = one("Glycémie à jeun   1.15   H", 1);
        assertEquals(1.15, e.value());
        assertNull(e.unit());
        assertEquals(1, e.notes().size());
        assertTrue(e.notes().get(0).contains("Unité non trouvée"));
    }

    @Test
    void reversedIntervalIsDroppedAndReported() {
        Extracted e = one("Glycémie à jeun   1.15 g/L   1.10 - 0.70", 1);
        assertNull(e.refMin());
        assertNull(e.refMax());
        assertTrue(e.notes().get(0).contains("illisible"));
    }

    @Test
    void noIntervalPrintedIsNotAnUncertainty() {
        Extracted e = one("Glycémie à jeun   1.15 g/L", 1);
        assertNull(e.refMin());
        assertNull(e.refText());
        assertTrue(e.notes().isEmpty());
    }

    @Test
    void oldApiStillReturnsPlainValues() {
        Map<Long, Double> m = parser.parse("HbA1c   6,8 %   4,0 à 5,6", catalogue);
        assertEquals(6.8, m.get(2L));
    }
}
