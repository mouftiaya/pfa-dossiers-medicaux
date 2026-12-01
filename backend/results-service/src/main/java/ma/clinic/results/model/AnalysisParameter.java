package ma.clinic.results.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Catalogue of the analysis parameters the system knows (glycemia, HbA1c, ...).
 * Only these parameters are extracted from an uploaded document; everything else is ignored.
 *
 * IMPORTANT: refMin / refMax is the single general ADULT interval of the first version of the catalogue. The
 * reference intervals by population (sex, age) are in {@link ReferenceInterval} and the therapeutic targets of
 * patients with diabetes in {@link ClinicalTarget} / {@link PatientTarget}. validMin / validMax are technical limits
 * (impossible values), criticalLow / criticalHigh the default critical thresholds: four separate notions.
 */
@Entity
@Table(name = "analysis_parameters")
public class AnalysisParameter {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 40)
    private String code;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false, length = 20)
    private String unit;

    private Double refMin;

    private Double refMax;

    /** Physiologically possible range: a value outside it is a typing/extraction error (INVALID). */
    private Double validMin;

    private Double validMax;

    /** Dangerous limits (a value below criticalLow / above criticalHigh is CRITICAL_*). */
    private Double criticalLow;

    private Double criticalHigh;

    /** Other ways the parameter is written on a paper, separated by ";" (used to find it in the text). */
    @Column(length = 500)
    private String aliases;

    /** Where the technical (possible range) and critical limits come from. Null for catalogues of the first version. */
    @Column(length = 400)
    private String limitsSource;

    @Column(nullable = false)
    private boolean active = true;

    protected AnalysisParameter() {
    }

    public AnalysisParameter(String code, String label, String unit, Double refMin, Double refMax, String aliases) {
        this.code = code;
        this.label = label;
        this.unit = unit;
        this.refMin = refMin;
        this.refMax = refMax;
        this.aliases = aliases;
    }

    public AnalysisParameter(String code, String label, String unit, Double refMin, Double refMax, String aliases,
                             Double validMin, Double validMax, Double criticalLow, Double criticalHigh) {
        this(code, label, unit, refMin, refMax, aliases);
        setLimits(validMin, validMax, criticalLow, criticalHigh);
    }

    public void setLimits(Double validMin, Double validMax, Double criticalLow, Double criticalHigh) {
        this.validMin = validMin;
        this.validMax = validMax;
        this.criticalLow = criticalLow;
        this.criticalHigh = criticalHigh;
    }

    public String getLimitsSource() {
        return limitsSource;
    }

    public void setLimitsSource(String limitsSource) {
        this.limitsSource = limitsSource;
    }

    public Double getValidMin() {
        return validMin;
    }

    public Double getValidMax() {
        return validMax;
    }

    public Double getCriticalLow() {
        return criticalLow;
    }

    public Double getCriticalHigh() {
        return criticalHigh;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    public String getUnit() {
        return unit;
    }

    public Double getRefMin() {
        return refMin;
    }

    public Double getRefMax() {
        return refMax;
    }

    public String getAliases() {
        return aliases;
    }

    public boolean isActive() {
        return active;
    }
}
