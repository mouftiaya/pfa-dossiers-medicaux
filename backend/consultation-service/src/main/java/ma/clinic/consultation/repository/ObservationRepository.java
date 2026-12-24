package ma.clinic.consultation.repository;

import java.util.List;
import java.util.Optional;

import ma.clinic.consultation.model.Observation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObservationRepository extends JpaRepository<Observation, Long> {

    Optional<Observation> findByConsultationId(Long consultationId);

    /** Chronological order (oldest first), the id breaks ties. */
    List<Observation> findByPatientIdOrderByRecordedAtAscIdAsc(Long patientId);

    /** Most recent first, validated consultations only (what the patient may see). */
    List<Observation> findByPatientIdAndValidatedTrueOrderByRecordedAtDescIdDesc(Long patientId);
}
