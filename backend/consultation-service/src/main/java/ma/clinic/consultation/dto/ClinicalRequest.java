package ma.clinic.consultation.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Clinical content typed by the doctor. Every field is optional; the BMI is computed, never typed. */
public record ClinicalRequest(
        @Size(max = 1000) String mainComplaint,
        @Size(max = 100) String diabetesType,
        @Size(max = 100) String diabetesDuration,
        @Size(max = 2000) String personalHistory,
        @Size(max = 2000) String familyHistory,
        @Size(max = 1000) String allergies,
        @Size(max = 2000) String currentTreatment,
        @DecimalMin("1") @DecimalMax("500") Double weightKg,
        @DecimalMin("30") @DecimalMax("260") Double heightCm,
        @Pattern(regexp = "^$|\\d{2,3}\\s*/\\s*\\d{2,3}$", message = "Format attendu : 120/80") String bloodPressure,
        @Min(20) @Max(300) Integer heartRate,
        @DecimalMin("20") @DecimalMax("800") Double capillaryGlucoseMgDl,
        @Size(max = 3000) String clinicalObservations,
        @Size(max = 2000) String glycemicAssessment,
        @Size(max = 2000) String hypoHyperHistory,
        @Size(max = 3000) String assessment,
        @Size(max = 2000) String conclusion,
        @Size(max = 3000) String recommendations,
        @Size(max = 3000) String treatmentInstructions,
        @Size(max = 2000) String followUp,
        LocalDate nextAppointment,
        @Size(max = 2000) String additionalNotes) {
}
