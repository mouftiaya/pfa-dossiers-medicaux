package ma.clinic.consultation.repository;

import java.util.List;
import java.util.Optional;

import ma.clinic.consultation.model.Prescription;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {

    Optional<Prescription> findByConsultationId(Long consultationId);

    List<Prescription> findByPatientId(Long patientId);
}
