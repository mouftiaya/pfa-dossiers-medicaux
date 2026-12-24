package ma.clinic.results.model;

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

/** One measured value of a catalogue parameter inside a LabResult. */
@Entity
@Table(name = "lab_values")
public class LabValue {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lab_result_id")
    private LabResult labResult;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "parameter_id")
    private AnalysisParameter parameter;

    @Column(name = "measured_value", nullable = false)
    private Double value;

    /**
     * Flag computed with the catalogue alone when the value was created. Kept for old rows and as a fallback:
     * the interpretation shown to users is recomputed at every read (patient context, targets), see
     * ma.clinic.results.interpretation.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ValueFlag flag;

    // ---- provenance (all nullable: rows of the first version have none of them) ----

    /** What was written on the paper / typed, before conversion to the catalogue unit. */
    @Column(name = "entered_value")
    private Double enteredValue;

    @Column(name = "entered_unit", length = 20)
    private String enteredUnit;

    /** Reference interval printed by the laboratory (converted to the catalogue unit) and its original text. */
    @Column(name = "lab_ref_min")
    private Double labRefMin;

    @Column(name = "lab_ref_max")
    private Double labRefMax;

    @Column(name = "lab_ref_text", length = 80)
    private String labRefText;

    /** true when the value was read from a document; a person who types or corrects a value makes it false. */
    private Boolean extracted;

    /** What was uncertain in the extraction, separated by "|". */
    @Column(name = "extraction_notes", length = 600)
    private String extractionNotes;

    protected LabValue() {
    }

    public LabValue(LabResult labResult, AnalysisParameter parameter, Double value) {
        this.labResult = labResult;
        this.parameter = parameter;
        this.value = value;
        this.flag = flagFor(parameter, value);
    }

    /** Keeps what was written on the document next to the converted value. */
    public void setProvenance(Double enteredValue, String enteredUnit, Double labRefMin, Double labRefMax,
                              String labRefText, boolean extracted, String extractionNotes) {
        this.enteredValue = enteredValue;
        this.enteredUnit = enteredUnit;
        this.labRefMin = labRefMin;
        this.labRefMax = labRefMax;
        this.labRefText = labRefText;
        this.extracted = extracted;
        this.extractionNotes = extractionNotes;
    }

    public Double getEnteredValue() {
        return enteredValue;
    }

    public String getEnteredUnit() {
        return enteredUnit;
    }

    public Double getLabRefMin() {
        return labRefMin;
    }

    public Double getLabRefMax() {
        return labRefMax;
    }

    public String getLabRefText() {
        return labRefText;
    }

    public boolean isExtracted() {
        return Boolean.TRUE.equals(extracted);
    }

    public String getExtractionNotes() {
        return extractionNotes;
    }

    /**
     * INVALID (impossible value) first, then CRITICAL_*, then LOW / HIGH from the reference range, else NORMAL.
     * Every limit is optional: a parameter without it simply never gets that flag.
     */
    public static ValueFlag flagFor(AnalysisParameter parameter, double value) {
        if ((parameter.getValidMin() != null && value < parameter.getValidMin())
                || (parameter.getValidMax() != null && value > parameter.getValidMax())) {
            return ValueFlag.INVALID;
        }
        if (parameter.getCriticalLow() != null && value < parameter.getCriticalLow()) {
            return ValueFlag.CRITICAL_LOW;
        }
        if (parameter.getCriticalHigh() != null && value > parameter.getCriticalHigh()) {
            return ValueFlag.CRITICAL_HIGH;
        }
        if (parameter.getRefMin() != null && value < parameter.getRefMin()) {
            return ValueFlag.LOW;
        }
        if (parameter.getRefMax() != null && value > parameter.getRefMax()) {
            return ValueFlag.HIGH;
        }
        return ValueFlag.NORMAL;
    }

    public Long getId() {
        return id;
    }

    public LabResult getLabResult() {
        return labResult;
    }

    public AnalysisParameter getParameter() {
        return parameter;
    }

    public Double getValue() {
        return value;
    }

    public ValueFlag getFlag() {
        return flag;
    }
}
