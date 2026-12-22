package ma.clinic.consultation.model;

/** Life cycle of a consultation. Rows created before this field existed are treated as COMPLETED. */
public enum ConsultationStatus {
    SCHEDULED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED
}
