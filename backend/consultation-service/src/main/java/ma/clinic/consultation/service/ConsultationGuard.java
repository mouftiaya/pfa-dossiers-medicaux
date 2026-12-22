package ma.clinic.consultation.service;

import ma.clinic.consultation.model.ConsultationRecord;
import ma.clinic.consultation.model.DocumentStatus;
import ma.clinic.consultation.repository.ConsultationRecordRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Protects official consultations: once the doctor has validated one, the original endpoints (update, diagnosis,
 * delete, cancel) refuse to change it; the only way is the amendment process, which keeps an audit trail.
 * Consultations created before version 9 have no clinical record and are not concerned.
 */
@Component
public class ConsultationGuard {

    private final ConsultationRecordRepository records;

    public ConsultationGuard(ConsultationRecordRepository records) {
        this.records = records;
    }

    public void assertNotValidated(Long consultationId) {
        boolean validated = records.findByConsultationId(consultationId)
                .map(r -> r.getStatus() == DocumentStatus.VALIDATED).orElse(false);
        if (validated) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This consultation is validated: use the amendment process (POST /api/consultations/" + consultationId
                            + "/amend) to correct it");
        }
    }

    /** Keeps the draft record in step when the visit is cancelled. */
    @Transactional
    public void markCancelled(Long consultationId) {
        records.findByConsultationId(consultationId).ifPresent((ConsultationRecord r) -> {
            r.setStatus(DocumentStatus.CANCELLED);
            records.save(r);
        });
    }
}
