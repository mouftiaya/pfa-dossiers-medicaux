package ma.clinic.consultation.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import ma.clinic.consultation.model.ObservationParameter;

/** Pure rules of the observations (no database): BMI, blood pressure parsing, validation, comparison. */
public final class ObservationRules {

    private ObservationRules() {
    }

    /** What the doctor typed for one visit. Every field is optional. */
    public record Input(Double weightKg, Double heightCm, String bloodPressure, Integer heartRate, Double glucoseMgDl) {
    }

    /** A stored observation reduced to what the comparison needs. */
    public record Snapshot(Long observationId, LocalDateTime at, Map<ObservationParameter, Double> values) {
    }

    public record Row(ObservationParameter parameter, String label, String unit, Double previous, Double current,
                      Double change) {
    }

    /** BMI = kg / m², full precision (round only for display). null when weight or height is missing or invalid. */
    public static Double bmiPrecise(Double weightKg, Double heightCm) {
        if (weightKg == null || heightCm == null || weightKg <= 0 || heightCm <= 0) {
            return null;
        }
        double m = heightCm / 100.0;
        return weightKg / (m * m);
    }

    public static Double round1(Double v) {
        return v == null ? null : Math.round(v * 10.0) / 10.0;
    }

    /** "120/80" -> {120, 80}; null when empty or malformed; systolic must be above diastolic. */
    public static int[] parseBloodPressure(String bp) {
        if (bp == null || bp.isBlank()) {
            return null;
        }
        String[] parts = bp.trim().split("\\s*/\\s*");
        if (parts.length != 2) {
            return null;
        }
        try {
            int sys = Integer.parseInt(parts[0]);
            int dia = Integer.parseInt(parts[1]);
            return sys > dia ? new int[] {sys, dia} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * The values to store for this visit. Implausible values are rejected (IllegalArgumentException) instead of being
     * silently dropped; the BMI is computed from the weight and the height of THIS observation only.
     */
    public static Map<ObservationParameter, Double> values(Input in) {
        Map<ObservationParameter, Double> m = new EnumMap<>(ObservationParameter.class);
        put(m, ObservationParameter.WEIGHT, in.weightKg());
        put(m, ObservationParameter.HEIGHT, in.heightCm());
        if (in.bloodPressure() != null && !in.bloodPressure().isBlank()) {
            int[] bp = parseBloodPressure(in.bloodPressure());
            if (bp == null) {
                throw new IllegalArgumentException("Tension invalide (format attendu : 120/80, systolique > diastolique)");
            }
            put(m, ObservationParameter.SYSTOLIC, (double) bp[0]);
            put(m, ObservationParameter.DIASTOLIC, (double) bp[1]);
        }
        put(m, ObservationParameter.HEART_RATE, in.heartRate() == null ? null : in.heartRate().doubleValue());
        put(m, ObservationParameter.GLUCOSE, in.glucoseMgDl());
        Double bmi = bmiPrecise(m.get(ObservationParameter.WEIGHT), m.get(ObservationParameter.HEIGHT));
        if (bmi != null && ObservationParameter.BMI.plausible(bmi)) {
            m.put(ObservationParameter.BMI, bmi);
        }
        return m;
    }

    private static void put(Map<ObservationParameter, Double> m, ObservationParameter p, Double v) {
        if (v == null) {
            return;
        }
        if (!p.plausible(v)) {
            throw new IllegalArgumentException(p.label() + " invalide : " + v + " " + p.unit());
        }
        m.put(p, v);
    }

    /** Row per parameter present in at least one of the two observations; change = current - previous when both exist. */
    public static List<Row> compare(Snapshot previous, Snapshot current) {
        List<Row> rows = new ArrayList<>();
        for (ObservationParameter p : ObservationParameter.values()) {
            Double a = previous == null ? null : previous.values().get(p);
            Double b = current == null ? null : current.values().get(p);
            if (a == null && b == null) {
                continue;
            }
            Double change = a != null && b != null ? round1(b - a) : null;
            rows.add(new Row(p, p.label(), p.unit(), a, b, change));
        }
        return rows;
    }
}
