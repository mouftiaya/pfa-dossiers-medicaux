package ma.clinic.consultation.model;

/** Official state of a medical record or document: only VALIDATED ones are official. */
public enum DocumentStatus {
    DRAFT, VALIDATED, CANCELLED
}
