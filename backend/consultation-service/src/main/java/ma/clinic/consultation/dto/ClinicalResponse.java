package ma.clinic.consultation.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;

import ma.clinic.consultation.model.ConsultationRecord;
import ma.clinic.consultation.model.DocumentStatus;

public record ClinicalResponse(
        Long consultationId, DocumentStatus status, int version, String consultationNumber, String doctor,
        String mainComplaint, String diabetesType, String diabetesDuration, String personalHistory,
        String familyHistory, String allergies, String currentTreatment, Double weightKg, Double heightCm, Double bmi,
        String bloodPressure, Integer heartRate, Double capillaryGlucoseMgDl, String clinicalObservations,
        String glycemicAssessment, String hypoHyperHistory, String assessment, String conclusion,
        String recommendations, String treatmentInstructions, String followUp, LocalDate nextAppointment,
        String additionalNotes, String validatedBy, LocalDateTime validatedAt, LocalDateTime updatedAt) {

    public static ClinicalResponse from(ConsultationRecord r) {
        return new ClinicalResponse(r.getConsultationId(), r.getStatus(), r.getVersion(), r.getConsultationNumber(),
                r.getDoctor(), r.getMainComplaint(), r.getDiabetesType(), r.getDiabetesDuration(),
                r.getPersonalHistory(), r.getFamilyHistory(), r.getAllergies(), r.getCurrentTreatment(),
                r.getWeightKg(), r.getHeightCm(), r.getBmi(), r.getBloodPressure(), r.getHeartRate(),
                r.getCapillaryGlucoseMgDl(), r.getClinicalObservations(), r.getGlycemicAssessment(),
                r.getHypoHyperHistory(), r.getAssessment(), r.getConclusion(), r.getRecommendations(),
                r.getTreatmentInstructions(), r.getFollowUp(), r.getNextAppointment(), r.getAdditionalNotes(),
                r.getValidatedBy(), r.getValidatedAt(), r.getUpdatedAt());
    }
}
