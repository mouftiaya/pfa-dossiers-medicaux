package ma.clinic.results.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import ma.clinic.results.dto.ResultDtos.ParameterDto;
import ma.clinic.results.dto.ResultDtos.PatientContextDto;

/** Objects of the targets / reference-data API. */
public final class TargetDtos {

    private TargetDtos() {
    }

    /** The diabetologist's target for one patient and one parameter (catalogue unit). note = clinical justification. */
    public record IndividualTargetRequest(
            @PositiveOrZero Double targetMin,
            @PositiveOrZero Double targetMax,
            @PositiveOrZero Double criticalLow,
            @PositiveOrZero Double criticalHigh,
            @NotBlank @Size(min = 5, max = 500) String note,
            LocalDate effectiveFrom) {
    }

    public record IndividualTargetDto(
            Long id,
            Double targetMin,
            Double targetMax,
            Double criticalLow,
            Double criticalHigh,
            String note,
            String setBy,
            LocalDateTime setAt,
            LocalDate effectiveFrom) {
    }

    public record GeneralTargetDto(
            Double targetMin,
            Double targetMax,
            String source,
            String version,
            boolean clinicianReviewed,
            String note) {
    }

    /**
     * One parameter, for one patient. effective = INDIVIDUAL (the doctor's target is used), GUIDELINE (a general rule
     * applies) or NONE (no target: the reference interval is the only comparison; explanation says why).
     */
    public record TargetRow(
            ParameterDto parameter,
            String effective,
            IndividualTargetDto individual,
            GeneralTargetDto general,
            String explanation) {
    }

    public record TargetOverview(
            PatientContextDto context,
            List<TargetRow> rows) {
    }

    // ---------- the configured reference data (transparency: every interval has its source) ----------

    public record ReferenceIntervalDto(
            String parameterCode,
            String parameterLabel,
            String unit,
            String sex,
            Integer ageMin,
            Integer ageMax,
            Boolean pregnant,
            Double refMin,
            Double refMax,
            String population,
            String source,
            String version,
            boolean clinicianReviewed) {
    }

    public record ClinicalTargetDto(
            String parameterCode,
            String parameterLabel,
            String unit,
            String diabetesType,
            Integer ageMin,
            Integer ageMax,
            String sex,
            Boolean pregnant,
            Double targetMin,
            Double targetMax,
            Double criticalLow,
            Double criticalHigh,
            String source,
            String version,
            boolean clinicianReviewed,
            String note) {
    }

    public record ReferenceData(
            List<ReferenceIntervalDto> referenceIntervals,
            List<ClinicalTargetDto> clinicalTargets) {
    }
}
