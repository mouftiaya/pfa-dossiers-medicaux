package ma.clinic.consultation.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.Predicate;
import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.ConsultationStatus;
import org.springframework.data.jpa.domain.Specification;

/** Optional filters combined with AND; a null filter is ignored (built with Specifications, no null-parameter SQL). */
public final class ConsultationSearch {

    private ConsultationSearch() {
    }

    public static Specification<Consultation> of(Long patientId, String doctor, ConsultationStatus status,
                                                 LocalDate from, LocalDate to, String text) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (patientId != null) {
                p.add(cb.equal(root.get("patientId"), patientId));
            }
            if (doctor != null && !doctor.isBlank()) {
                p.add(cb.equal(root.get("createdBy"), doctor.trim()));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (from != null) {
                p.add(cb.greaterThanOrEqualTo(root.get("consultationDate"), from));
            }
            if (to != null) {
                p.add(cb.lessThanOrEqualTo(root.get("consultationDate"), to));
            }
            if (text != null && !text.isBlank()) {
                String like = "%" + text.trim().toLowerCase() + "%";
                p.add(cb.or(
                        cb.like(cb.lower(root.get("reason")), like),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("diagnosis"), "")), like),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("notes"), "")), like),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("symptoms"), "")), like)));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }
}
