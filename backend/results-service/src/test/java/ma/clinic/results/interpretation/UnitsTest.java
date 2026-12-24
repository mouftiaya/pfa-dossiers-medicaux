package ma.clinic.results.interpretation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import ma.clinic.results.interpretation.Units.UnitDef;
import org.junit.jupiter.api.Test;

class UnitsTest {

    private static final List<UnitDef> GLUCOSE = List.of(
            new UnitDef("mg/dL", 0.01, 0), new UnitDef("mmol/L", 0.18016, 0));
    private static final List<UnitDef> HBA1C = List.of(new UnitDef("mmol/mol", 0.09148, 2.152));
    private static final List<UnitDef> CREATININE = List.of(
            new UnitDef("mg/dL", 10, 0), new UnitDef("µmol/L", 0.11312, 0));

    @Test
    void canonicalUnitIsAcceptedInAnyWriting() {
        assertEquals(1.0, Units.find(GLUCOSE, "g/L", "G/L").factorToBase());
        assertEquals(1.0, Units.find(GLUCOSE, "g/L", " g / l ").factorToBase());
        assertEquals(1.0, Units.find(GLUCOSE, "g/L", null).factorToBase(), "no unit written = canonical unit");
    }

    @Test
    void glucoseConversions() {
        assertEquals(1.15, Units.clean(Units.find(GLUCOSE, "g/L", "mg/dL").toBase(115)), 1e-9);
        assertEquals(1.0, Units.clean(Units.find(GLUCOSE, "g/L", "mmol/L").toBase(5.55)), 0.001);
    }

    @Test
    void hba1cMmolPerMolToPercent() {
        assertEquals(6.8, Units.find(HBA1C, "%", "mmol/mol").toBase(51), 0.02);
        assertEquals(7.0, Units.find(HBA1C, "%", "mmol/mol").toBase(53), 0.01);
    }

    @Test
    void creatinineMicromolesAcceptBothMuCharacters() {
        assertNotNull(Units.find(CREATININE, "mg/L", "µmol/L"));
        assertNotNull(Units.find(CREATININE, "mg/L", "μmol/L"));
        assertEquals(10.0, Units.find(CREATININE, "mg/L", "µmol/L").toBase(88.4), 0.01);
    }

    @Test
    void unknownUnitIsNeverGuessed() {
        assertNull(Units.find(GLUCOSE, "g/L", "mEq/L"));
    }
}
