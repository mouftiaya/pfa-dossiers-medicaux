package ma.clinic.results.model;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * General therapeutic target for a clinical context (diabetes type / age / sex / pregnancy; null = any), taken from a
 * documented guideline. Only parameters that have a validated target are configured here: for every other
 * parameter the laboratory reference interval is the only comparison (no target is invented).
 * Optional critical limits override the catalogue's for this context.
 */
@Entity
@Table(name = "clinical_targets")
public class ClinicalTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "parameter_id")
    private AnalysisParameter parameter;

    /** TYPE_1, TYPE_2, GESTATIONAL, OTHER or null (any type). */
    @Column(length = 20)
    private String diabetesType;

    private Integer ageMin;

    private Integer ageMax;

    @Column(length = 1)
    private String sex;

    private Boolean pregnant;

    private Double targetMin;

    private Double targetMax;

    private Double criticalLow;

    private Double criticalHigh;

    @Column(nullable = false, length = 400)
    private String source;

    @Column(length = 120)
    private String version;

    @Column(nullable = false)
    private boolean clinicianReviewed;

    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(length = 500)
    private String note;

    @Column(nullable = false)
    private boolean active = true;

    protected ClinicalTarget() {
    }

    public ClinicalTarget(AnalysisParameter parameter, String diabetesType, Integer ageMin, Integer ageMax,
                          String sex, Boolean pregnant, Double targetMin, Double targetMax,
                          String source, String version, String note) {
        this.parameter = parameter;
        this.diabetesType = diabetesType;
        this.ageMin = ageMin;
        this.ageMax = ageMax;
        this.sex = sex;
        this.pregnant = pregnant;
        this.targetMin = targetMin;
        this.targetMax = targetMax;
        this.source = source;
        this.version = version;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public AnalysisParameter getParameter() {
        return parameter;
    }

    public String getDiabetesType() {
        return diabetesType;
    }

    public Integer getAgeMin() {
        return ageMin;
    }

    public Integer getAgeMax() {
        return ageMax;
    }

    public String getSex() {
        return sex;
    }

    public Boolean getPregnant() {
        return pregnant;
    }

    public Double getTargetMin() {
        return targetMin;
    }

    public Double getTargetMax() {
        return targetMax;
    }

    public Double getCriticalLow() {
        return criticalLow;
    }

    public Double getCriticalHigh() {
        return criticalHigh;
    }

    public String getSource() {
        return source;
    }

    public String getVersion() {
        return version;
    }

    public boolean isClinicianReviewed() {
        return clinicianReviewed;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public LocalDate getEffectiveTo() {
        return effectiveTo;
    }

    public String getNote() {
        return note;
    }

    public boolean isActive() {
        return active;
    }
}
