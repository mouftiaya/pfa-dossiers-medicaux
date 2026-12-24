package ma.clinic.consultation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import ma.clinic.consultation.model.DocumentStatus;
import org.junit.jupiter.api.Test;

class ClinicalRulesTest {

    @Test
    void bmiIsRoundedAndNullWhenMissing() {
        assertEquals(22.9, ClinicalRules.bmi(70.0, 175.0), 0.0001);
        assertNull(ClinicalRules.bmi(null, 175.0));
        assertNull(ClinicalRules.bmi(70.0, 0.0));
    }

    @Test
    void numbersAreStable() {
        assertEquals("ORD-2026-000087", ClinicalRules.number("ORD", 2026, 87L));
        assertEquals("PAT-2026-045", ClinicalRules.patientCode(2026, 45L));
    }

    @Test
    void scenarioDocuments() {
        assertEquals(List.of("CONSULTATION_REPORT", "PRESCRIPTION"), ClinicalRules.documentsToGenerate(2, 0)); // A
        assertEquals(List.of("CONSULTATION_REPORT", "LAB_REQUEST"), ClinicalRules.documentsToGenerate(0, 3)); // B
        assertEquals(List.of("CONSULTATION_REPORT", "PRESCRIPTION", "LAB_REQUEST"), ClinicalRules.documentsToGenerate(1, 1)); // C
        assertEquals(List.of("CONSULTATION_REPORT"), ClinicalRules.documentsToGenerate(0, 0)); // D
    }

    @Test
    void expectedTypesFollowTheGenerationMatrix() {
        var R = ma.clinic.consultation.model.DocumentType.CONSULTATION_REPORT;
        var P = ma.clinic.consultation.model.DocumentType.PRESCRIPTION;
        var L = ma.clinic.consultation.model.DocumentType.LAB_REQUEST;
        assertEquals(List.of(R, P, L), ClinicalRules.expectedTypes(2, 3)); // medications + tests
        assertEquals(List.of(R, P), ClinicalRules.expectedTypes(1, 0));    // medications only
        assertEquals(List.of(R, L), ClinicalRules.expectedTypes(0, 4));    // tests only
        assertEquals(List.of(R), ClinicalRules.expectedTypes(0, 0));       // neither: the report is still produced
    }

    @Test
    void aDraftWithAReasonCanBeValidated() {
        assertTrue(ClinicalRules.validationProblems(DocumentStatus.DRAFT, false, "Suivi", true, 2, 2, true, 3).isEmpty());
    }

    @Test
    void validationIsRefusedWhenItShouldBe() {
        assertFalse(ClinicalRules.validationProblems(DocumentStatus.VALIDATED, false, "Suivi", false, 0, 0, false, 0).isEmpty());
        assertFalse(ClinicalRules.validationProblems(DocumentStatus.DRAFT, true, "Suivi", false, 0, 0, false, 0).isEmpty());
        assertFalse(ClinicalRules.validationProblems(DocumentStatus.DRAFT, false, " ", false, 0, 0, false, 0).isEmpty());
        assertFalse(ClinicalRules.validationProblems(DocumentStatus.DRAFT, false, "Suivi", true, 1, 2, false, 0).isEmpty());
    }

    @Test
    void onlyDraftsAreEditable() {
        assertTrue(ClinicalRules.isEditable(null));
        assertTrue(ClinicalRules.isEditable(DocumentStatus.DRAFT));
        assertFalse(ClinicalRules.isEditable(DocumentStatus.VALIDATED));
        assertFalse(ClinicalRules.isEditable(DocumentStatus.CANCELLED));
    }
}
