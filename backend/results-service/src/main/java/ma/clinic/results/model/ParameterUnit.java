package ma.clinic.results.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * An alternative unit of a catalogue parameter and its exact conversion to the catalogue unit:
 * canonical = entered * factorToBase + offsetToBase.
 */
@Entity
@Table(name = "parameter_units", uniqueConstraints = @UniqueConstraint(columnNames = {"parameter_id", "unit"}))
public class ParameterUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "parameter_id")
    private AnalysisParameter parameter;

    @Column(nullable = false, length = 20)
    private String unit;

    @Column(name = "factor_to_base", nullable = false)
    private double factorToBase;

    @Column(name = "offset_to_base", nullable = false)
    private double offsetToBase;

    protected ParameterUnit() {
    }

    public ParameterUnit(AnalysisParameter parameter, String unit, double factorToBase, double offsetToBase) {
        this.parameter = parameter;
        this.unit = unit;
        this.factorToBase = factorToBase;
        this.offsetToBase = offsetToBase;
    }

    public Long getId() {
        return id;
    }

    public AnalysisParameter getParameter() {
        return parameter;
    }

    public String getUnit() {
        return unit;
    }

    public double getFactorToBase() {
        return factorToBase;
    }

    public double getOffsetToBase() {
        return offsetToBase;
    }
}
