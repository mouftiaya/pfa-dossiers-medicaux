package ma.clinic.results.repository;

import java.util.List;

import ma.clinic.results.model.PatientTarget;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PatientTargetRepository extends JpaRepository<PatientTarget, Long> {

    List<PatientTarget> findByPatientIdAndActiveTrue(Long patientId);

    List<PatientTarget> findByPatientIdAndParameterIdAndActiveTrue(Long patientId, Long parameterId);

    /** All versions, newest first (history). */
    List<PatientTarget> findByPatientIdAndParameterIdOrderByIdDesc(Long patientId, Long parameterId);
}
