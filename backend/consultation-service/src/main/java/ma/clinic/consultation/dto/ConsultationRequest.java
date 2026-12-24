package ma.clinic.consultation.dto;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ma.clinic.consultation.model.ConsultationStatus;

/**
 * The first six components are the original request (still accepted as is). The others are optional: the date
 * rule (not in the future, unless the consultation is SCHEDULED) is checked by the service, not by an annotation.
 */
public record ConsultationRequest(
        @NotNull Long patientId,
        @NotNull LocalDate consultationDate,
        @NotBlank @Size(max = 500) String reason,
        @Size(max = 4000) String notes,
        @Size(max = 1000) String prescribedAnalyses,
        @Size(max = 2000) String diagnosis,
        ConsultationStatus status,
        LocalTime appointmentTime,
        @Size(max = 2000) String symptoms,
        @Size(max = 2000) String observations,
        @Size(max = 2000) String treatment,
        @Size(max = 2000) String recommendations,
        @Size(max = 1000) String followUp,
        LocalDate followUpDate) {
}
