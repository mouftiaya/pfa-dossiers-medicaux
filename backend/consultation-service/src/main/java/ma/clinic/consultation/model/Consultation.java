package ma.clinic.consultation.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "consultations")
public class Consultation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Reference to a patient of patient-service (no foreign key: each service owns its own database)
    @Column(nullable = false)
    private Long patientId;

    @Column(nullable = false)
    private LocalDate consultationDate;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(length = 4000)
    private String notes;

    @Column(length = 1000)
    private String prescribedAnalyses;

    @Column(length = 2000)
    private String diagnosis;

    // --- Added in version 8: every new column is nullable, so existing data is untouched ---

    /** Null for rows created before version 8: read as COMPLETED (see getStatus). */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ConsultationStatus status;

    /** Optional time of the appointment (for SCHEDULED consultations). */
    private LocalTime appointmentTime;

    @Column(length = 2000)
    private String symptoms;

    @Column(length = 2000)
    private String observations;

    /** Treatment and recommendations decided by the doctor (never filled in by the AI). */
    @Column(length = 2000)
    private String treatment;

    @Column(length = 2000)
    private String recommendations;

    @Column(length = 1000)
    private String followUp;

    private LocalDate followUpDate;

    private String completedBy;

    private LocalDateTime completedAt;

    private LocalDateTime updatedAt;

    // Username of the doctor who recorded the visit
    @Column(nullable = false, updatable = false)
    private String createdBy;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public ConsultationStatus getStatus() {
        return status == null ? ConsultationStatus.COMPLETED : status;
    }

    public void setStatus(ConsultationStatus status) {
        this.status = status;
    }

    public LocalTime getAppointmentTime() {
        return appointmentTime;
    }

    public void setAppointmentTime(LocalTime appointmentTime) {
        this.appointmentTime = appointmentTime;
    }

    public String getSymptoms() {
        return symptoms;
    }

    public void setSymptoms(String symptoms) {
        this.symptoms = symptoms;
    }

    public String getObservations() {
        return observations;
    }

    public void setObservations(String observations) {
        this.observations = observations;
    }

    public String getTreatment() {
        return treatment;
    }

    public void setTreatment(String treatment) {
        this.treatment = treatment;
    }

    public String getRecommendations() {
        return recommendations;
    }

    public void setRecommendations(String recommendations) {
        this.recommendations = recommendations;
    }

    public String getFollowUp() {
        return followUp;
    }

    public void setFollowUp(String followUp) {
        this.followUp = followUp;
    }

    public LocalDate getFollowUpDate() {
        return followUpDate;
    }

    public void setFollowUpDate(LocalDate followUpDate) {
        this.followUpDate = followUpDate;
    }

    public String getCompletedBy() {
        return completedBy;
    }

    public void setCompletedBy(String completedBy) {
        this.completedBy = completedBy;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getPatientId() {
        return patientId;
    }

    public void setPatientId(Long patientId) {
        this.patientId = patientId;
    }

    public LocalDate getConsultationDate() {
        return consultationDate;
    }

    public void setConsultationDate(LocalDate consultationDate) {
        this.consultationDate = consultationDate;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public String getPrescribedAnalyses() {
        return prescribedAnalyses;
    }

    public void setPrescribedAnalyses(String prescribedAnalyses) {
        this.prescribedAnalyses = prescribedAnalyses;
    }

    public String getDiagnosis() {
        return diagnosis;
    }

    public void setDiagnosis(String diagnosis) {
        this.diagnosis = diagnosis;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
