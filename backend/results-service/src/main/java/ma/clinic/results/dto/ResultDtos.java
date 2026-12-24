package ma.clinic.results.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import ma.clinic.results.interpretation.Interpretation;
import ma.clinic.results.model.EntryMode;
import ma.clinic.results.model.ReviewStatus;
import ma.clinic.results.model.ValueFlag;

/** Request and response objects of the results API. */
public final class ResultDtos {

    private ResultDtos() {
    }

    // ---------- requests ----------

    /**
     * One value typed or corrected by a person. unit (optional) is the unit written on the paper: a supported unit is
     * converted to the catalogue unit, an unsupported one is refused. labRefMin / labRefMax / labRefText (optional)
     * are the laboratory's own reference interval, in the same unit as the value; they are kept as printed.
     */
    public record ValueInput(
            @NotNull Long parameterId,
            @NotNull @PositiveOrZero Double value,
            @Size(max = 20) String unit,
            @PositiveOrZero Double labRefMin,
            @PositiveOrZero Double labRefMax,
            @Size(max = 80) String labRefText) {

        /** Value in the catalogue unit, no laboratory interval (compatible with the first version of the API). */
        public ValueInput(Long parameterId, Double value) {
            this(parameterId, value, null, null, null, null);
        }
    }

    /** Manual entry of a whole result (no file). */
    public record ResultRequest(
            @NotNull Long patientId,
            Long consultationId,
            @NotNull @PastOrPresent LocalDate resultDate,
            @NotEmpty @Valid List<ValueInput> values) {
    }

    /** Replaces the values of a result still pending review. */
    public record ValuesRequest(
            @NotEmpty @Valid List<ValueInput> values) {
    }

    public record CorrectionRequest(
            @NotBlank @Size(max = 1000) String note) {
    }

    // ---------- responses ----------

    public record ParameterDto(
            Long id,
            String code,
            String label,
            String unit,
            Double refMin,
            Double refMax,
            Double validMin,
            Double validMax,
            Double criticalLow,
            Double criticalHigh,
            /** Where the possible-range and critical limits come from. */
            String limitsSource,
            /** The catalogue unit first, then the other units that are accepted (and converted). */
            List<String> supportedUnits) {
    }

    /**
     * flag: compatibility field (graphs, AI diagnosis): follows the clinical target when there is one, else the
     * reference interval. interpretation: the full picture (reference, target, critical, verification, sources).
     * enteredValue / enteredUnit: what was written on the paper before conversion; labRefText: the laboratory's
     * printed interval; extracted: read from a document and not corrected since.
     */
    public record ValueDto(
            Long id,
            ParameterDto parameter,
            Double value,
            ValueFlag flag,
            Interpretation interpretation,
            Double enteredValue,
            String enteredUnit,
            String labRefText,
            boolean extracted) {
    }

    /** Patient data the interpretation was based on (age on the result date). */
    public record PatientContextDto(
            Integer age,
            String sex,
            String diabetesType,
            Boolean pregnant,
            boolean available) {
    }

    public record ResultDto(
            Long id,
            Long patientId,
            Long consultationId,
            LocalDate resultDate,
            String fileName,
            boolean hasFile,
            EntryMode entryMode,
            ReviewStatus status,
            String reviewNote,
            String uploadedBy,
            LocalDateTime uploadedAt,
            String validatedBy,
            LocalDateTime validatedAt,
            List<ValueDto> values,
            PatientContextDto patientContext) {
    }

    /** Answer to an upload: the created result and what the extraction found. */
    public record UploadResponse(
            ResultDto result,
            boolean extracted,
            int recognizedCount,
            String message) {
    }

    public record EvolutionPoint(
            Long resultId,
            LocalDate date,
            Double value,
            ValueFlag flag,
            Interpretation interpretation) {
    }

    public record EvolutionResponse(
            ParameterDto parameter,
            List<EvolutionPoint> points) {
    }

    /** One parameter compared across several results; change = last value - first value. */
    public record ComparisonRow(
            ParameterDto parameter,
            List<EvolutionPoint> points,
            Double change) {
    }
}
