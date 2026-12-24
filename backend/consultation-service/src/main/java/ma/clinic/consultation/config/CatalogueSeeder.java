package ma.clinic.consultation.config;

import ma.clinic.consultation.model.LaboratoryTest;
import ma.clinic.consultation.repository.LaboratoryTestRepository;
import ma.clinic.consultation.service.DefaultCatalogue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Adds the standard tests that are missing from the catalogue (matched by code). Existing rows, including the ones an
 * administrator renamed, reordered or deactivated, are never touched, so it is safe at every start-up.
 */
@Component
public class CatalogueSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CatalogueSeeder.class);

    private final LaboratoryTestRepository tests;

    public CatalogueSeeder(LaboratoryTestRepository tests) {
        this.tests = tests;
    }

    @Override
    public void run(ApplicationArguments args) {
        int added = 0;
        for (DefaultCatalogue.Entry e : DefaultCatalogue.entries()) {
            if (tests.findByCode(e.code()).isEmpty()) {
                LaboratoryTest t = new LaboratoryTest();
                t.setCode(e.code());
                t.setLabel(e.label());
                t.setCategory(e.category());
                t.setCategoryOrder(e.categoryOrder());
                t.setTestOrder(e.testOrder());
                t.setActive(true);
                tests.save(t);
                added++;
            }
        }
        if (added > 0) {
            log.info("Laboratory catalogue: {} test(s) added", added);
        }
    }
}
