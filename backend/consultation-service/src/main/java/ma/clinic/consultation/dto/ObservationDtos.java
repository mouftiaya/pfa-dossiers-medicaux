package ma.clinic.consultation.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import ma.clinic.consultation.model.Observation;
import ma.clinic.consultation.model.ObservationParameter;
import ma.clinic.consultation.service.ObservationRules;

public final class ObservationDtos {

    private ObservationDtos() {
    }

    public record ValueDto(ObservationParameter parameter, String label, String unit, Double value) {
    }

    /** Flat convenience fields for the screens + the generic list (new parameters appear there without changes). */
    public record ObservationDto(Long id, Long patientId, Long consultationId, LocalDateTime recordedAt,
                                 String recordedBy, boolean validated, Double weightKg, Double heightCm, Double bmi,
                                 Integer systolic, Integer diastolic, String bloodPressure, Integer heartRate,
                                 Double glucoseMgDl, List<ValueDto> values) {

        public static ObservationDto from(Observation o) {
            java.util.Map<ObservationParameter, Double> m = new java.util.EnumMap<>(ObservationParameter.class);
            o.getValues().forEach(v -> m.put(v.getParameter(), v.getValue()));
            Double sys = m.get(ObservationParameter.SYSTOLIC);
            Double dia = m.get(ObservationParameter.DIASTOLIC);
            Double hr = m.get(ObservationParameter.HEART_RATE);
            return new ObservationDto(o.getId(), o.getPatientId(), o.getConsultationId(), o.getRecordedAt(),
                    o.getRecordedBy(), o.isValidated(), m.get(ObservationParameter.WEIGHT),
                    m.get(ObservationParameter.HEIGHT), ObservationRules.round1(m.get(ObservationParameter.BMI)),
                    sys == null ? null : sys.intValue(), dia == null ? null : dia.intValue(),
                    sys != null && dia != null ? sys.intValue() + "/" + dia.intValue() : null,
                    hr == null ? null : hr.intValue(), m.get(ObservationParameter.GLUCOSE),
                    java.util.Arrays.stream(ObservationParameter.values()).filter(m::containsKey)
                            .map(p -> new ValueDto(p, p.label(), p.unit(),
                                    p == ObservationParameter.BMI ? ObservationRules.round1(m.get(p)) : m.get(p)))
                            .toList());
        }
    }

    public record RowDto(ObservationParameter parameter, String label, String unit, Double previous, Double current,
                         Double change) {
    }

    /** previous and current are null when fewer than two observations exist. */
    public record ComparisonDto(ObservationDto previous, ObservationDto current, List<RowDto> rows) {
    }

    /** One point of the history of one parameter. */
    public record PointDto(Long observationId, Long consultationId, LocalDateTime recordedAt, Double value,
                           String unit) {
    }

    /** What the patient dashboard may show: nothing else from the clinical record. */
    public record PatientSummaryDto(boolean hasData, Double weightKg, Double heightCm, Double bmi,
                                    LocalDate lastMeasurementDate) {
    }
}
