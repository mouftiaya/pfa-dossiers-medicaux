package ma.clinic.consultation.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.clinic.consultation.model.DocumentStatus;
import ma.clinic.consultation.model.Prescription;
import ma.clinic.consultation.model.PrescriptionItem;

public final class PrescriptionDtos {

    private PrescriptionDtos() {
    }

    public record ItemRequest(
            @NotBlank @Size(max = 200) String medicationName,
            @Size(max = 100) String dosage,
            @Size(max = 100) String pharmaceuticalForm,
            @Size(max = 100) String route,
            @Size(max = 200) String frequency,
            @Size(max = 1000) String instructions,
            @Size(max = 100) String duration,
            @Size(max = 100) String quantity,
            @Size(max = 1000) String notes) {
    }

    public record PrescriptionRequest(
            @Valid @Size(max = 30) List<ItemRequest> items,
            @Size(max = 2000) String additionalInstructions,
            LocalDate nextAppointment) {
    }

    public record ItemResponse(Long id, int position, String medicationName, String dosage, String pharmaceuticalForm,
                               String route, String frequency, String instructions, String duration, String quantity,
                               String notes) {
        static ItemResponse from(PrescriptionItem i) {
            return new ItemResponse(i.getId(), i.getPosition(), i.getMedicationName(), i.getDosage(),
                    i.getPharmaceuticalForm(), i.getRoute(), i.getFrequency(), i.getInstructions(), i.getDuration(),
                    i.getQuantity(), i.getNotes());
        }
    }

    public record PrescriptionResponse(Long id, Long consultationId, Long patientId, String number,
                                       DocumentStatus status, String additionalInstructions, LocalDate nextAppointment,
                                       String createdBy, LocalDateTime createdAt, String validatedBy,
                                       LocalDateTime validatedAt, List<ItemResponse> items) {
        public static PrescriptionResponse from(Prescription p) {
            return new PrescriptionResponse(p.getId(), p.getConsultationId(), p.getPatientId(), p.getNumber(),
                    p.getStatus(), p.getAdditionalInstructions(), p.getNextAppointment(), p.getCreatedBy(),
                    p.getCreatedAt(), p.getValidatedBy(), p.getValidatedAt(),
                    p.getItems().stream().map(ItemResponse::from).toList());
        }
    }
}
