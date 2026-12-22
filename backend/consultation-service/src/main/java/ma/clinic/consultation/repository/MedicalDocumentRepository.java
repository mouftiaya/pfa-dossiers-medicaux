package ma.clinic.consultation.repository;

import java.util.List;
import java.util.Optional;

import ma.clinic.consultation.model.DocumentType;
import ma.clinic.consultation.model.MedicalDocument;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicalDocumentRepository extends JpaRepository<MedicalDocument, Long> {

    List<MedicalDocument> findByPatientIdOrderByCreatedAtDesc(Long patientId);

    List<MedicalDocument> findByConsultationIdOrderByCreatedAtDesc(Long consultationId);

    Optional<MedicalDocument> findFirstByConsultationIdAndTypeOrderByVersionDesc(Long consultationId, DocumentType type);

    List<MedicalDocument> findByConsultationIdAndTypeAndSupersededAtIsNull(Long consultationId, DocumentType type);
}
