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
 * Biological reference interval of a parameter for a population (sex / age / pregnancy; null = any), in the
 * catalogue unit, with its source and version. It describes the healthy reference population and says nothing
 * about the therapeutic target of a patient with diabetes (see {@link ClinicalTarget}).
 */
@Entity
@Table(name = "reference_intervals")
public class ReferenceInterval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "parameter_id")
    private AnalysisParameter parameter;

    /** "F", "M" or null (any). */
    @Column(length = 1)
    private String sex;

    private Integer ageMin;

    private Integer ageMax;

    /** TRUE = only pregnant, FALSE = only not pregnant, null = any. */
    private Boolean pregnant;

    private Double refMin;

    private Double refMax;

    /** Human description of the population, e.g. "Femme adulte". */
    @Column(nullable = false, length = 200)
    private String population;

    @Column(nullable = false, length = 400)
    private String source;

    @Column(length = 120)
    private String version;

    /** false until the cabinet's doctor has confirmed the interval. */
    @Column(nullable = false)
    private boolean clinicianReviewed;

    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(nullable = false)
    private boolean active = true;

    protected ReferenceInterval() {
    }

    public ReferenceInterval(AnalysisParameter parameter, String sex, Integer ageMin, Integer ageMax, Boolean pregnant,
                             Double refMin, Double refMax, String population, String source, String version) {
        this.parameter = parameter;
        this.sex = sex;
        this.ageMin = ageMin;
        this.ageMax = ageMax;
        this.pregnant = pregnant;
        this.refMin = refMin;
        this.refMax = refMax;
        this.population = population;
        this.source = source;
        this.version = version;
    }

    public Long getId() {
        return id;
    }

    public AnalysisParameter getParameter() {
        return parameter;
    }

    public String getSex() {
        return sex;
    }

    public Integer getAgeMin() {
        return ageMin;
    }

    public Integer getAgeMax() {
        return ageMax;
    }

    public Boolean getPregnant() {
        return pregnant;
    }

    public Double getRefMin() {
        return refMin;
    }

    public Double getRefMax() {
        return refMax;
    }

    public String getPopulation() {
        return population;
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

    public boolean isActive() {
        return active;
    }
}
