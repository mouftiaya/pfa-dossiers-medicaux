package ma.clinic.consultation.controller;

import java.util.List;
import java.util.Locale;

import jakarta.validation.Valid;
import ma.clinic.consultation.client.AuditClient;
import ma.clinic.consultation.dto.LabDtos.ActiveRequest;
import ma.clinic.consultation.dto.LabDtos.CatalogueEntryRequest;
import ma.clinic.consultation.dto.LabDtos.CatalogueUpdateRequest;
import ma.clinic.consultation.dto.LabDtos.TestResponse;
import ma.clinic.consultation.model.LaboratoryTest;
import ma.clinic.consultation.repository.LaboratoryTestRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Catalogue of laboratory tests. Doctor and assistant read the active tests; the administrator manages the catalogue
 * (add, rename, reorder, deactivate). A test is never deleted so old requests keep their meaning.
 */
@RestController
@RequestMapping("/api/lab-catalogue")
public class LabCatalogueController {

    private final LaboratoryTestRepository tests;
    private final AuditClient audit;

    public LabCatalogueController(LaboratoryTestRepository tests, AuditClient audit) {
        this.tests = tests;
        this.audit = audit;
    }

    @GetMapping
    public List<TestResponse> list(@RequestParam(defaultValue = "false") boolean includeInactive,
                                   Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        List<LaboratoryTest> all = includeInactive && admin
                ? tests.findAllByOrderByCategoryOrderAscTestOrderAscLabelAsc()
                : tests.findByActiveTrueOrderByCategoryOrderAscTestOrderAscLabelAsc();
        return all.stream().map(TestResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TestResponse create(@Valid @RequestBody CatalogueEntryRequest request, Authentication authentication) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        if (tests.findByCode(code).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A test with this code already exists");
        }
        LaboratoryTest t = new LaboratoryTest();
        t.setCode(code);
        t.setLabel(request.label().trim());
        t.setCategory(request.category().trim().toUpperCase(Locale.ROOT));
        t.setCategoryOrder(request.categoryOrder() == null ? 99 : request.categoryOrder());
        t.setTestOrder(request.testOrder() == null ? 99 : request.testOrder());
        t.setActive(true);
        LaboratoryTest saved = tests.save(t);
        audit.record(authentication.getName(), "LAB_CATALOGUE_CREATE", "lab-test:" + code, "SUCCESS", null);
        return TestResponse.from(saved);
    }

    @PutMapping("/{id}")
    public TestResponse update(@PathVariable Long id, @Valid @RequestBody CatalogueUpdateRequest request,
                               Authentication authentication) {
        LaboratoryTest t = find(id);
        t.setLabel(request.label().trim());
        t.setCategory(request.category().trim().toUpperCase(Locale.ROOT));
        if (request.categoryOrder() != null) {
            t.setCategoryOrder(request.categoryOrder());
        }
        if (request.testOrder() != null) {
            t.setTestOrder(request.testOrder());
        }
        LaboratoryTest saved = tests.save(t);
        audit.record(authentication.getName(), "LAB_CATALOGUE_UPDATE", "lab-test:" + t.getCode(), "SUCCESS", null);
        return TestResponse.from(saved);
    }

    @PatchMapping("/{id}/active")
    public TestResponse setActive(@PathVariable Long id, @RequestBody ActiveRequest request, Authentication authentication) {
        LaboratoryTest t = find(id);
        t.setActive(request.active());
        LaboratoryTest saved = tests.save(t);
        audit.record(authentication.getName(), "LAB_CATALOGUE_ACTIVE", "lab-test:" + t.getCode(), "SUCCESS",
                String.valueOf(request.active()));
        return TestResponse.from(saved);
    }

    private LaboratoryTest find(Long id) {
        return tests.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Test not found"));
    }
}
