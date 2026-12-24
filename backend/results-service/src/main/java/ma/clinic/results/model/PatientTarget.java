package ma.clinic.results.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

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
 * Target set by the diabetologist for ONE patient and ONE parameter (canonical unit). It always wins over the general
 * targets. Never edited in place: a new version supersedes the previous one (active = false), so the history of
 * what was in force, who set it and why is kept.
 */
@Entity
@Table(name = "patient_targets")
public class PatientTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long patientId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "parameter_id")
    private AnalysisParameter parameter;

    private Double targetMin;

    private Double targetMax;

    private Double criticalLow;

    private Double criticalHigh;

    /** Why this target (clinical justification): required. */
    @Column(nullable = false, length = 500)
    private String note;

    @Column(nullable = false, length = 100)
    private String setBy;

    @Column(nullable = false)
    private LocalDateTime setAt;

    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    @Column(nullable = false)
    private boolean active = true;

    private LocalDateTime supersededAt;

    protected PatientTarget() {
    }

    public PatientTarget(Long patientId, AnalysisParameter parameter, Double targetMin, Double targetMax,
                         Double criticalLow, Double criticalHigh, String note, String setBy, LocalDate effectiveFrom) {
        this.patientId = patientId;
        this.parameter = parameter;
        this.targetMin = targetMin;
        this.targetMax = targetMax;
        this.criticalLow = criticalLow;
        this.criticalHigh = criticalHigh;
        this.note = note;
        this.setBy = setBy;
        this.setAt = LocalDateTime.now();
        this.effectiveFrom = effectiveFrom;
    }

    /** Ends this version; it stays in the table as history. */
    public void supersede() {
        this.active = false;
        this.supersededAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getPatientId() {
        return patientId;
    }

    public AnalysisParameter getParameter() {
        return parameter;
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

    public String getNote() {
        return note;
    }

    public String getSetBy() {
        return setBy;
    }

    public LocalDateTime getSetAt() {
        return setAt;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getSupersededAt() {
        return supersededAt;
    }
}
