package ma.clinic.patient.service;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.Predicate;
import ma.clinic.patient.model.DiabetesType;
import ma.clinic.patient.model.Patient;
import org.springframework.data.jpa.domain.Specification;

/** Optional filters combined with AND; a null filter is ignored. */
public final class PatientSearch {

    private PatientSearch() {
    }

    public static Specification<Patient> of(String text, DiabetesType diabetesType) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (text != null && !text.isBlank()) {
                for (String word : text.trim().toLowerCase().split("\\s+")) { // every word must match the first or last name
                    String like = "%" + word + "%";
                    p.add(cb.or(cb.like(cb.lower(root.get("firstName")), like),
                            cb.like(cb.lower(root.get("lastName")), like)));
                }
            }
            if (diabetesType != null) {
                p.add(cb.equal(root.get("diabetesType"), diabetesType));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }
}
