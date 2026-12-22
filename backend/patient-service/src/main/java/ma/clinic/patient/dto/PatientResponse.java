package ma.clinic.patient.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import ma.clinic.patient.model.DiabetesType;
import ma.clinic.patient.model.Patient;

/** Same field names as the former entity JSON plus the new ones, so the Angular app keeps working. */
public record PatientResponse(
        Long id,
        String firstName,
        String lastName,
        LocalDate dateOfBirth,
        String gender,
        String phone,
        String email,
        DiabetesType diabetesType,
        Boolean pregnant,
        String allergies,
        String medicalHistory,
        String medicalConditions,
        String emergencyContactName,
        String emergencyContactPhone,
        String emergencyContactRelation,
        LocalDateTime createdAt,
        String cin,
        String allergyStatus,
        List<AllergyDto> allergyEntries) {

    public record AllergyDto(Long id, String code, String name, String category, String reaction, String severity,
                             boolean confirmed) {
    }

    public static PatientResponse from(Patient p) {
        return new PatientResponse(p.getId(), p.getFirstName(), p.getLastName(), p.getDateOfBirth(), p.getGender(),
                p.getPhone(), p.getEmail(), p.getDiabetesType(), p.getPregnant(), p.getAllergies(),
                p.getMedicalHistory(), p.getMedicalConditions(), p.getEmergencyContactName(),
                p.getEmergencyContactPhone(), p.getEmergencyContactRelation(), p.getCreatedAt(), p.getCin(),
                p.getAllergyStatus(),
                p.getAllergyEntries().stream().map(a -> new AllergyDto(a.getId(), a.getCode(), a.getName(),
                        a.getCategory(), a.getReaction(), a.getSeverity(), a.isConfirmed())).toList());
    }
}
