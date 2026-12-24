package ma.clinic.consultation.repository;

import java.util.List;

import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.ConsultationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ConsultationRepository extends JpaRepository<Consultation, Long>, JpaSpecificationExecutor<Consultation> {

    List<Consultation> findByPatientIdOrderByConsultationDateDescIdDesc(Long patientId);

    /** One-time, safe data fix at startup: rows created before the status existed were already held visits. */
    @Transactional
    @Modifying
    @Query("update Consultation c set c.status = :status where c.status is null")
    int fillMissingStatus(ConsultationStatus status);
}
