package ma.clinic.consultation.model;

/**
 * Measurements that can be recorded in an observation. The unit and the plausible range live here, so a new
 * parameter (waist circumference, temperature...) is one new line and needs no schema change (values are rows).
 */
public enum ObservationParameter {
    WEIGHT("Poids", "kg", 1, 500),
    HEIGHT("Taille", "cm", 30, 260),
    BMI("IMC", "kg/m²", 5, 100),
    SYSTOLIC("Tension systolique", "mmHg", 40, 320),
    DIASTOLIC("Tension diastolique", "mmHg", 20, 220),
    HEART_RATE("Fréquence cardiaque", "bpm", 20, 300),
    GLUCOSE("Glycémie capillaire", "mg/dL", 20, 800);

    private final String label;
    private final String unit;
    private final double min;
    private final double max;

    ObservationParameter(String label, String unit, double min, double max) {
        this.label = label;
        this.unit = unit;
        this.min = min;
        this.max = max;
    }

    public String label() {
        return label;
    }

    public String unit() {
        return unit;
    }

    public boolean plausible(double value) {
        return value >= min && value <= max;
    }
}
