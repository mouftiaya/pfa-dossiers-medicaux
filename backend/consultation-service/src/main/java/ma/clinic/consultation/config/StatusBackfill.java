package ma.clinic.consultation.config;

import ma.clinic.consultation.model.ConsultationStatus;
import ma.clinic.consultation.repository.ConsultationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Fills the new status column for existing rows (only where it is empty). Nothing is deleted or reset. */
@Component
public class StatusBackfill implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StatusBackfill.class);

    private final ConsultationRepository consultations;

    public StatusBackfill(ConsultationRepository consultations) {
        this.consultations = consultations;
    }

    @Override
    public void run(ApplicationArguments args) {
        int n = consultations.fillMissingStatus(ConsultationStatus.COMPLETED);
        if (n > 0) {
            log.info("{} existing consultation(s) marked COMPLETED", n);
        }
    }
}
