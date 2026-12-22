package ma.clinic.patient.dto;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import ma.clinic.patient.model.DiabetesType;

public record PatientRequest(
        @NotBlank @Size(max = 100) String firstName,
        @NotBlank @Size(max = 100) String lastName,
        @NotNull @Past LocalDate dateOfBirth,
        @Size(max = 20) String gender,
        @Size(max = 30) String phone,
        @Email @Size(max = 150) String email,
        DiabetesType diabetesType,
        @Size(max = 1000) String allergies,
        @Size(max = 4000) String medicalHistory,
        /** Women only; null = not recorded. */
        Boolean pregnant,
        @Size(max = 1000) String medicalConditions,
        @Size(max = 150) String emergencyContactName,
        @Size(max = 30) String emergencyContactPhone,
        @Size(max = 50) String emergencyContactRelation,
        /** National ID card number; optional. */
        @Size(max = 30) String cin,
        /** UNKNOWN, NONE_KNOWN or KNOWN. Null = nothing stated. */
        @Size(max = 20) String allergyStatus,
        /** Null = leave the allergies unchanged; an empty list = no allergy selected. */
        @Valid @Size(max = 30) List<AllergyEntry> allergyEntries,
        /** true = the user checked the possible duplicate and wants to register anyway. */
        Boolean confirmPossibleDuplicate) {

    public record AllergyEntry(
            @Size(max = 40) String code,
            @Size(max = 150) String name,
            @Size(max = 200) String reaction,
            @Size(max = 20) String severity,
            Boolean confirmed) {
    }
}
