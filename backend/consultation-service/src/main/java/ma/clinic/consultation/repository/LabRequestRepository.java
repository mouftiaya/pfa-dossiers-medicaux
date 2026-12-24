package ma.clinic.consultation.repository;

import java.util.List;
import java.util.Optional;

import ma.clinic.consultation.model.LabRequest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LabRequestRepository extends JpaRepository<LabRequest, Long> {

    Optional<LabRequest> findByConsultationId(Long consultationId);

    List<LabRequest> findByPatientId(Long patientId);
}
