package ma.clinic.consultation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import ma.clinic.consultation.model.ObservationParameter;
import ma.clinic.consultation.service.ObservationRules.Input;
import ma.clinic.consultation.service.ObservationRules.Row;
import ma.clinic.consultation.service.ObservationRules.Snapshot;
import org.junit.jupiter.api.Test;

class ObservationRulesTest {

    private static Snapshot snap(long id, LocalDateTime at, Input in) {
        return new Snapshot(id, at, ObservationRules.values(in));
    }

    private static Row row(List<Row> rows, ObservationParameter p) {
        return rows.stream().filter(r -> r.parameter() == p).findFirst().orElseThrow();
    }

    @Test
    void bmiIsComputedFromTheSameObservationAndRoundedOnlyForDisplay() {
        Map<ObservationParameter, Double> v = ObservationRules.values(new Input(50.0, 158.0, "120/80", 75, null));
        assertEquals(50.0 / (1.58 * 1.58), v.get(ObservationParameter.BMI), 1e-9); // full precision stored
        assertEquals(20.0, ObservationRules.round1(v.get(ObservationParameter.BMI)), 1e-9);
        assertEquals(120.0, v.get(ObservationParameter.SYSTOLIC), 0);
        assertEquals(80.0, v.get(ObservationParameter.DIASTOLIC), 0);
        assertEquals(75.0, v.get(ObservationParameter.HEART_RATE), 0);
    }

    @Test
    void noBmiWhenHeightOrWeightIsMissingOrInvalid() {
        assertTrue(!ObservationRules.values(new Input(50.0, null, null, null, null)).containsKey(ObservationParameter.BMI));
        assertTrue(!ObservationRules.values(new Input(null, 158.0, null, null, null)).containsKey(ObservationParameter.BMI));
        assertNull(ObservationRules.bmiPrecise(0.0, 158.0));
        assertNull(ObservationRules.bmiPrecise(50.0, -1.0));
    }

    @Test
    void implausibleOrMalformedValuesAreRefusedNotSilentlyDropped() {
        for (Input bad : List.of(new Input(900.0, null, null, null, null), new Input(null, null, "80/120", null, null),
                new Input(null, null, "abc", null, null), new Input(null, null, null, 5, null))) {
            try {
                ObservationRules.values(bad);
                throw new AssertionError("should have been refused: " + bad);
            } catch (IllegalArgumentException expected) {
                // ok
            }
        }
    }

    @Test
    void emptyInputGivesNoObservationValues() {
        assertTrue(ObservationRules.values(new Input(null, null, null, null, null)).isEmpty());
        assertTrue(ObservationRules.values(new Input(null, null, " ", null, null)).isEmpty());
    }

    @Test
    void secondConsultationComparesWithTheFirstWhichStaysIntact() {
        // two separate snapshots = two stored observations: the second never replaces the first
        Snapshot first = snap(1, LocalDateTime.of(2026, 1, 10, 9, 0), new Input(50.0, 158.0, "120/80", 75, null));
        Snapshot second = snap(2, LocalDateTime.of(2026, 4, 10, 9, 0), new Input(53.0, 158.0, "125/80", 78, null));
        assertEquals(50.0, first.values().get(ObservationParameter.WEIGHT), 0); // first preserved
        List<Row> rows = ObservationRules.compare(first, second);
        assertEquals(3.0, row(rows, ObservationParameter.WEIGHT).change(), 1e-9);
        assertEquals(0.0, row(rows, ObservationParameter.HEIGHT).change(), 1e-9);
        assertEquals(1.2, row(rows, ObservationParameter.BMI).change(), 1e-9);
        assertEquals(21.2, ObservationRules.round1(row(rows, ObservationParameter.BMI).current()), 1e-9);
        assertEquals(5.0, row(rows, ObservationParameter.SYSTOLIC).change(), 1e-9);
        assertEquals(0.0, row(rows, ObservationParameter.DIASTOLIC).change(), 1e-9);
        assertEquals(3.0, row(rows, ObservationParameter.HEART_RATE).change(), 1e-9);
    }

    @Test
    void parameterMissingInOneVisitHasNoChangeButStillAppears() {
        Snapshot first = snap(1, LocalDateTime.of(2026, 1, 10, 9, 0), new Input(50.0, 158.0, null, null, 110.0));
        Snapshot second = snap(2, LocalDateTime.of(2026, 4, 10, 9, 0), new Input(53.0, null, null, 70, null));
        List<Row> rows = ObservationRules.compare(first, second);
        assertNull(row(rows, ObservationParameter.HEIGHT).change());
        assertNull(row(rows, ObservationParameter.HEIGHT).current());
        assertEquals(110.0, row(rows, ObservationParameter.GLUCOSE).previous(), 0);
        assertNull(row(rows, ObservationParameter.BMI).current()); // no height in the second visit: BMI not invented
    }

    @Test
    void bloodPressureParsing() {
        assertEquals(120, ObservationRules.parseBloodPressure(" 120 / 80 ")[0]);
        assertNull(ObservationRules.parseBloodPressure("120"));
        assertNull(ObservationRules.parseBloodPressure(""));
        assertNull(ObservationRules.parseBloodPressure("80/80"));
    }
}
