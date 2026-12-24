package ma.clinic.consultation.repository;

import java.util.List;

import ma.clinic.consultation.model.ConsultationAmendment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultationAmendmentRepository extends JpaRepository<ConsultationAmendment, Long> {

    List<ConsultationAmendment> findByConsultationIdOrderByCreatedAtDesc(Long consultationId);
}
