package ma.clinic.consultation.service;

import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import ma.clinic.consultation.dto.ObservationDtos.ComparisonDto;
import ma.clinic.consultation.dto.ObservationDtos.ObservationDto;
import ma.clinic.consultation.dto.ObservationDtos.PatientSummaryDto;
import ma.clinic.consultation.dto.ObservationDtos.PointDto;
import ma.clinic.consultation.dto.ObservationDtos.RowDto;
import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.Observation;
import ma.clinic.consultation.model.ObservationParameter;
import ma.clinic.consultation.repository.ObservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ObservationService {

    private final ObservationRepository observations;

    public ObservationService(ObservationRepository observations) {
        this.observations = observations;
    }

    /**
     * Stores the measurements of this consultation as its own observation. Other consultations' observations are never
     * touched. When every measurement has been cleared from the draft, the draft's observation is removed.
     */
    @Transactional
    public void recordForConsultation(Consultation c, ObservationRules.Input input, String user) {
        Map<ObservationParameter, Double> values;
        try {
            values = ObservationRules.values(input);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
        Optional<Observation> existing = observations.findByConsultationId(c.getId());
        if (values.isEmpty()) {
            existing.ifPresent(observations::delete);
            return;
        }
        Observation o = existing.orElseGet(() -> {
            Observation n = new Observation();
            n.setPatientId(c.getPatientId());
            n.setConsultationId(c.getId());
            n.setRecordedAt(LocalDateTime.now());
            n.setRecordedBy(user);
            return n;
        });
        if (o.isValidated()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Validated measurements cannot be replaced");
        }
        o.replaceValues(values);
        observations.save(o);
    }

    /** Called when the consultation is validated (true) or reopened for amendment (false). */
    @Transactional
    public void setValidated(Long consultationId, boolean validated) {
        observations.findByConsultationId(consultationId).ifPresent(o -> {
            o.setValidated(validated);
            observations.save(o);
        });
    }

    @Transactional(readOnly = true)
    public Optional<ObservationDto> ofConsultation(Long consultationId) {
        return observations.findByConsultationId(consultationId).map(ObservationDto::from);
    }

    /** Complete history, oldest first. */
    @Transactional(readOnly = true)
    public List<ObservationDto> history(Long patientId) {
        return observations.findByPatientIdOrderByRecordedAtAscIdAsc(patientId).stream().map(ObservationDto::from).toList();
    }

    @Transactional(readOnly = true)
    public Optional<ObservationDto> latest(Long patientId) {
        List<Observation> all = observations.findByPatientIdOrderByRecordedAtAscIdAsc(patientId);
        return all.isEmpty() ? Optional.empty() : Optional.of(ObservationDto.from(all.get(all.size() - 1)));
    }

    /** Values of one parameter over time (only the observations that contain it), oldest first. */
    @Transactional(readOnly = true)
    public List<PointDto> parameterHistory(Long patientId, ObservationParameter parameter) {
        return observations.findByPatientIdOrderByRecordedAtAscIdAsc(patientId).stream()
                .flatMap(o -> o.getValues().stream().filter(v -> v.getParameter() == parameter)
                        .map(v -> new PointDto(o.getId(), o.getConsultationId(), o.getRecordedAt(),
                                parameter == ObservationParameter.BMI ? ObservationRules.round1(v.getValue()) : v.getValue(),
                                v.getUnit())))
                .toList();
    }

    /**
     * Compares two stored observations of the patient. Without ids: the latest against the one before it.
     * (The ids must belong to this patient.)
     */
    @Transactional(readOnly = true)
    public ComparisonDto compare(Long patientId, Long previousId, Long currentId) {
        List<Observation> all = observations.findByPatientIdOrderByRecordedAtAscIdAsc(patientId);
        Observation current;
        Observation previous;
        if (previousId == null && currentId == null) {
            if (all.size() < 2) {
                return new ComparisonDto(null, all.isEmpty() ? null : ObservationDto.from(all.get(0)), List.of());
            }
            current = all.get(all.size() - 1);
            previous = all.get(all.size() - 2);
        } else {
            current = pick(all, currentId);
            previous = pick(all, previousId);
        }
        ObservationRules.Snapshot a = snapshot(previous);
        ObservationRules.Snapshot b = snapshot(current);
        List<RowDto> rows = ObservationRules.compare(a, b).stream().map(r -> {
            boolean bmi = r.parameter() == ObservationParameter.BMI;
            return new RowDto(r.parameter(), r.label(), r.unit(), bmi ? ObservationRules.round1(r.previous()) : r.previous(),
                    bmi ? ObservationRules.round1(r.current()) : r.current(), r.change());
        }).toList();
        return new ComparisonDto(ObservationDto.from(previous), ObservationDto.from(current), rows);
    }

    /** The only clinical data the patient dashboard receives. Read from validated consultations only. */
    @Transactional(readOnly = true)
    public PatientSummaryDto patientSummary(Long patientId) {
        List<Observation> validated = observations.findByPatientIdAndValidatedTrueOrderByRecordedAtDescIdDesc(patientId);
        if (validated.isEmpty()) {
            return new PatientSummaryDto(false, null, null, null, null);
        }
        return new PatientSummaryDto(true, firstValue(validated, ObservationParameter.WEIGHT),
                firstValue(validated, ObservationParameter.HEIGHT),
                ObservationRules.round1(firstValue(validated, ObservationParameter.BMI)),
                validated.get(0).getRecordedAt().toLocalDate());
    }

    private static Double firstValue(List<Observation> newestFirst, ObservationParameter p) {
        for (Observation o : newestFirst) {
            for (var v : o.getValues()) {
                if (v.getParameter() == p) {
                    return v.getValue();
                }
            }
        }
        return null;
    }

    private static Observation pick(List<Observation> all, Long id) {
        return all.stream().filter(o -> o.getId().equals(id)).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Observation not found for this patient"));
    }

    private static ObservationRules.Snapshot snapshot(Observation o) {
        Map<ObservationParameter, Double> m = new EnumMap<>(ObservationParameter.class);
        o.getValues().forEach(v -> m.put(v.getParameter(), v.getValue()));
        return new ObservationRules.Snapshot(o.getId(), o.getRecordedAt(), m);
    }
}
