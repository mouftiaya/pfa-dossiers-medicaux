package ma.clinic.consultation.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** One measured value (parameter, value at full precision, unit) of an observation. */
@Entity
@Table(name = "patient_observation_values",
        uniqueConstraints = @UniqueConstraint(name = "uk_obs_value", columnNames = {"observation_id", "parameter"}))
public class ObservationValue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "observation_id", nullable = false)
    private Observation observation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ObservationParameter parameter;

    @Column(name = "measure_value", nullable = false)
    private double value;

    @Column(nullable = false, length = 20)
    private String unit;

    public Long getId() { return id; }
    public Observation getObservation() { return observation; }
    public void setObservation(Observation observation) { this.observation = observation; }
    public ObservationParameter getParameter() { return parameter; }
    public void setParameter(ObservationParameter parameter) { this.parameter = parameter; }
    public double getValue() { return value; }
    public void setValue(double value) { this.value = value; }
    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }
}
