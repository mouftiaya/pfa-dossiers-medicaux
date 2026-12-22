package ma.clinic.results.repository;

import java.util.List;

import ma.clinic.results.model.ParameterUnit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParameterUnitRepository extends JpaRepository<ParameterUnit, Long> {

    List<ParameterUnit> findByParameterId(Long parameterId);

    boolean existsByParameterIdAndUnit(Long parameterId, String unit);
}
