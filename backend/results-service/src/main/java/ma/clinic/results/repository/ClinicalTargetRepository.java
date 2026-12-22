package ma.clinic.results.repository;

import java.util.List;

import ma.clinic.results.model.ClinicalTarget;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClinicalTargetRepository extends JpaRepository<ClinicalTarget, Long> {

    List<ClinicalTarget> findByParameterIdAndActiveTrue(Long parameterId);

    List<ClinicalTarget> findByActiveTrueOrderByIdAsc();

    boolean existsByParameterIdAndSourceAndNote(Long parameterId, String source, String note);
}
