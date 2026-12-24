package ma.clinic.consultation.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.ConsultationStatus;

/** Same field names as the former entity JSON, plus the new fields: the Angular app keeps working. */
public record ConsultationResponse(
        Long id,
        Long patientId,
        LocalDate consultationDate,
        String reason,
        String notes,
        String prescribedAnalyses,
        String diagnosis,
        String createdBy,
        LocalDateTime createdAt,
        ConsultationStatus status,
        LocalTime appointmentTime,
        String symptoms,
        String observations,
        String treatment,
        String recommendations,
        String followUp,
        LocalDate followUpDate,
        String completedBy,
        LocalDateTime completedAt,
        LocalDateTime updatedAt) {

    public static ConsultationResponse from(Consultation c) {
        return new ConsultationResponse(c.getId(), c.getPatientId(), c.getConsultationDate(), c.getReason(),
                c.getNotes(), c.getPrescribedAnalyses(), c.getDiagnosis(), c.getCreatedBy(), c.getCreatedAt(),
                c.getStatus(), c.getAppointmentTime(), c.getSymptoms(), c.getObservations(), c.getTreatment(),
                c.getRecommendations(), c.getFollowUp(), c.getFollowUpDate(), c.getCompletedBy(),
                c.getCompletedAt(), c.getUpdatedAt());
    }
}
