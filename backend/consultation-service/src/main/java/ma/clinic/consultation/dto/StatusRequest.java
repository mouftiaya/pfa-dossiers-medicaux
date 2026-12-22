package ma.clinic.consultation.dto;

import jakarta.validation.constraints.NotNull;
import ma.clinic.consultation.model.ConsultationStatus;

public record StatusRequest(@NotNull ConsultationStatus status) {
}
