package ma.clinic.consultation.controller;

import java.util.List;

import ma.clinic.consultation.dto.DocumentDtos.ConsultationOverview;
import ma.clinic.consultation.service.ClinicalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Compact history lines (reference, status, counts) for doctor and assistant; no clinical text is returned. */
@RestController
@RequestMapping("/api/consultations/overview")
public class ConsultationOverviewController {

    private final ClinicalService service;

    public ConsultationOverviewController(ClinicalService service) {
        this.service = service;
    }

    @GetMapping
    public List<ConsultationOverview> ofPatient(@RequestParam Long patientId) {
        return service.overviewOfPatient(patientId);
    }
}
