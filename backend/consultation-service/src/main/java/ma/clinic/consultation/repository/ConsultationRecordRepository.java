package ma.clinic.consultation.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import ma.clinic.consultation.model.ConsultationRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsultationRecordRepository extends JpaRepository<ConsultationRecord, Long> {

    Optional<ConsultationRecord> findByConsultationId(Long consultationId);

    List<ConsultationRecord> findByConsultationIdIn(Collection<Long> consultationIds);
}
