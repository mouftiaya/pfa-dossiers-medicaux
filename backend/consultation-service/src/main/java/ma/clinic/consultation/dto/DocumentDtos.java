package ma.clinic.consultation.dto;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.clinic.consultation.model.DocumentStatus;
import ma.clinic.consultation.model.DocumentType;
import ma.clinic.consultation.model.MedicalDocument;

public final class DocumentDtos {

    private DocumentDtos() {
    }

    /** The storage key is internal and never returned: files are only reachable through the download endpoint. */
    public record DocumentDto(Long id, Long patientId, Long consultationId, DocumentType type, String fileName,
                              int version, DocumentStatus status, long sizeBytes, String createdBy,
                              LocalDateTime createdAt, boolean current) {
        public static DocumentDto from(MedicalDocument d) {
            return new DocumentDto(d.getId(), d.getPatientId(), d.getConsultationId(), d.getType(), d.getFileName(),
                    d.getVersion(), d.getStatus(), d.getSizeBytes(), d.getCreatedBy(), d.getCreatedAt(),
                    d.getSupersededAt() == null);
        }
    }

    /** One-call view of a consultation's documents. {@code missing} lists official documents that should exist but do not. */
    public record DocumentSummary(Long consultationId, String reference, DocumentStatus recordStatus,
                                  String consultationStatus, int version, int medicationCount, int testCount,
                                  List<DocumentDto> documents, List<DocumentType> missing) {
    }

    /** Compact line of the consultation history: what the doctor needs to see before opening the details. */
    public record ConsultationOverview(Long consultationId, String reference, DocumentStatus recordStatus,
                                       int medicationCount, int testCount, int documentCount) {
    }

    public record AmendRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    public record ValidationResponse(Long consultationId, DocumentStatus status, int version,
                                     List<DocumentDto> documents) {
    }
}
