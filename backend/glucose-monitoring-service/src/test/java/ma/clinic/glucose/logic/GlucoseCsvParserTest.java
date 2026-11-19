package ma.clinic.glucose.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;

import ma.clinic.glucose.logic.GlucoseCsvParser.Parsed;
import ma.clinic.glucose.model.MeasureContext;
import org.junit.jupiter.api.Test;

class GlucoseCsvParserTest {

    @Test
    void readsHeaderSemicolonFileWithMoment() {
        Parsed p = GlucoseCsvParser.parse(
                "Date;Heure;Glycémie (mg/dL);Moment;Remarque\n13/11/2026;07:30;112;À jeun;ok\n13/11/2026;13:10;180;Après repas;");
        assertEquals(2, p.rows().size());
        assertEquals(112.0, p.rows().get(0).valueMgDl());
        assertEquals(LocalDateTime.of(2026, 11, 13, 7, 30), p.rows().get(0).at());
        assertEquals(MeasureContext.FASTING, p.rows().get(0).context());
        assertEquals(MeasureContext.AFTER_MEAL, p.rows().get(1).context());
        assertTrue(p.errors().isEmpty());
    }

    @Test
    void convertsMmolAndInfersMoment() {
        Parsed p = GlucoseCsvParser.parse("date,time,glucose mmol/L\n2026-11-13,07:30,6.2\n2026-11-13,22:00,5.5");
        assertEquals(111.7, p.rows().get(0).valueMgDl());
        assertEquals(MeasureContext.FASTING, p.rows().get(0).context());
        assertEquals(MeasureContext.BEDTIME, p.rows().get(1).context());
    }

    @Test
    void headerlessFileWithoutUnitTreatsSmallValuesAsMmol() {
        Parsed p = GlucoseCsvParser.parse("13/11/2026 12:00;7,0\n13/11/2026 19:00;140");
        assertEquals(126.1, p.rows().get(0).valueMgDl());
        assertEquals(140.0, p.rows().get(1).valueMgDl());
    }

    @Test
    void reportsBadLinesAndKeepsTheGoodOnes() {
        Parsed p = GlucoseCsvParser.parse("13/11/2026 07:30;120\n32/13/2026 10:00;100\n13/11/2026 08:00;abc\n13/11/2026;110");
        assertEquals(1, p.rows().size());
        assertEquals(3, p.errors().size());
        assertTrue(p.errors().get(0).startsWith("Ligne 2"));
    }
}
