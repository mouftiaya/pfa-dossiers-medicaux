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

    public record AmendRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    public record ValidationResponse(Long consultationId, DocumentStatus status, int version,
                                     List<DocumentDto> documents) {
    }
}
