package ma.clinic.consultation.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import ma.clinic.consultation.model.LaboratoryTest;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LaboratoryTestRepository extends JpaRepository<LaboratoryTest, Long> {

    Optional<LaboratoryTest> findByCode(String code);

    List<LaboratoryTest> findByCodeIn(Collection<String> codes);

    List<LaboratoryTest> findAllByOrderByCategoryOrderAscTestOrderAscLabelAsc();

    List<LaboratoryTest> findByActiveTrueOrderByCategoryOrderAscTestOrderAscLabelAsc();
}
