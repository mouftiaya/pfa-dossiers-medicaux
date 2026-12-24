package ma.clinic.consultation.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * The measurements taken during ONE consultation. A new consultation always creates a new observation: earlier ones
 * are never overwritten (only the draft of the same consultation can be edited, and a validated one is frozen).
 */
@Entity
@Table(name = "patient_observations",
        indexes = @Index(name = "idx_obs_patient_date", columnList = "patientId, recordedAt"),
        uniqueConstraints = @UniqueConstraint(name = "uk_obs_consultation", columnNames = "consultationId"))
public class Observation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long patientId;

    /** The consultation that produced it (unique: one observation per consultation). */
    private Long consultationId;

    @Column(nullable = false)
    private LocalDateTime recordedAt;

    /** Username of the healthcare professional who recorded it. */
    @Column(nullable = false, length = 100)
    private String recordedBy;

    /** true once the consultation is validated; the patient dashboard only reads validated observations. */
    @Column(nullable = false)
    private boolean validated;

    @OneToMany(mappedBy = "observation", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<ObservationValue> values = new ArrayList<>();

    public Long getId() { return id; }
    public Long getPatientId() { return patientId; }
    public void setPatientId(Long patientId) { this.patientId = patientId; }
    public Long getConsultationId() { return consultationId; }
    public void setConsultationId(Long consultationId) { this.consultationId = consultationId; }
    public LocalDateTime getRecordedAt() { return recordedAt; }
    public void setRecordedAt(LocalDateTime recordedAt) { this.recordedAt = recordedAt; }
    public String getRecordedBy() { return recordedBy; }
    public void setRecordedBy(String recordedBy) { this.recordedBy = recordedBy; }
    public boolean isValidated() { return validated; }
    public void setValidated(boolean validated) { this.validated = validated; }
    public List<ObservationValue> getValues() { return values; }

    public void replaceValues(java.util.Map<ObservationParameter, Double> newValues) {
        values.clear();
        newValues.forEach((parameter, value) -> {
            ObservationValue v = new ObservationValue();
            v.setObservation(this);
            v.setParameter(parameter);
            v.setValue(value);
            v.setUnit(parameter.unit());
            values.add(v);
        });
    }
}
