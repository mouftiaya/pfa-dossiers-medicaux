package ma.clinic.results.repository;

import java.util.List;

import ma.clinic.results.model.ReferenceInterval;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReferenceIntervalRepository extends JpaRepository<ReferenceInterval, Long> {

    List<ReferenceInterval> findByParameterIdAndActiveTrue(Long parameterId);

    List<ReferenceInterval> findByActiveTrue();

    boolean existsByParameterIdAndPopulation(Long parameterId, String population);
}
