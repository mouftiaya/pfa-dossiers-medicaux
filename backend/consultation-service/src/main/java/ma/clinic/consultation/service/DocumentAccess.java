package ma.clinic.consultation.service;

import ma.clinic.consultation.model.DocumentStatus;

/**
 * Who may read a stored document (checked on the server for every download):
 * - the doctor sees every version;
 * - the assistant sees only the validated, current documents (she prints them but never edits clinical content);
 * - a patient sees only his own validated, current documents;
 * - nobody else (the administrator has no access to medical documents).
 */
public final class DocumentAccess {

    private DocumentAccess() {
    }

    public static boolean canRead(String role, Long callerPatientId, Long documentPatientId, DocumentStatus status,
                                  boolean current) {
        if (role == null) {
            return false;
        }
        return switch (role) {
            case "DOCTOR" -> true;
            case "ASSISTANT" -> status == DocumentStatus.VALIDATED && current;
            case "PATIENT" -> callerPatientId != null && callerPatientId.equals(documentPatientId)
                    && status == DocumentStatus.VALIDATED && current;
            default -> false;
        };
    }
}
