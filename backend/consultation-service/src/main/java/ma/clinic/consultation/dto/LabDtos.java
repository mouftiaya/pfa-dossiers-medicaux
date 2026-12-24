package ma.clinic.consultation.dto;

import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ma.clinic.consultation.model.DocumentStatus;
import ma.clinic.consultation.model.LabPriority;
import ma.clinic.consultation.model.LabRequest;
import ma.clinic.consultation.model.LaboratoryTest;

public final class LabDtos {

    private LabDtos() {
    }

    /** The doctor sends the codes of the tests he selected; nothing is added automatically. */
    public record LabRequestRequest(
            @Size(max = 80) List<@NotBlank String> testCodes,
            LabPriority priority,
            @Size(max = 2000) String clinicalIndication,
            @Size(max = 2000) String additionalInstructions) {
    }

    public record TestResponse(Long id, String code, String label, String category, int categoryOrder, int testOrder,
                               boolean active) {
        public static TestResponse from(LaboratoryTest t) {
            return new TestResponse(t.getId(), t.getCode(), t.getLabel(), t.getCategory(), t.getCategoryOrder(),
                    t.getTestOrder(), t.isActive());
        }
    }

    public record LabRequestResponse(Long id, Long consultationId, Long patientId, String number,
                                     DocumentStatus status, LabPriority priority, String clinicalIndication,
                                     String additionalInstructions, String createdBy, LocalDateTime createdAt,
                                     String validatedBy, LocalDateTime validatedAt, List<TestResponse> tests) {
        public static LabRequestResponse from(LabRequest r) {
            return new LabRequestResponse(r.getId(), r.getConsultationId(), r.getPatientId(), r.getNumber(),
                    r.getStatus(), r.getPriority(), r.getClinicalIndication(), r.getAdditionalInstructions(),
                    r.getCreatedBy(), r.getCreatedAt(), r.getValidatedBy(), r.getValidatedAt(),
                    r.getItems().stream().map(i -> TestResponse.from(i.getTest())).toList());
        }
    }

    public record CatalogueEntryRequest(
            @NotBlank @Size(max = 40) @Pattern(regexp = "[A-Z0-9_]+", message = "Majuscules, chiffres et _ seulement") String code,
            @NotBlank @Size(max = 150) String label,
            @NotBlank @Size(max = 80) String category,
            Integer categoryOrder,
            Integer testOrder) {
    }

    public record CatalogueUpdateRequest(
            @NotBlank @Size(max = 150) String label,
            @NotBlank @Size(max = 80) String category,
            Integer categoryOrder,
            Integer testOrder) {
    }

    public record ActiveRequest(boolean active) {
    }
}
