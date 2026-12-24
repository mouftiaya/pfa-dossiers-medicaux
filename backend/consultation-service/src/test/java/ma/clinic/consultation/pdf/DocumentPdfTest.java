package ma.clinic.consultation.pdf;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import ma.clinic.consultation.pdf.PdfData.Cabinet;
import ma.clinic.consultation.pdf.PdfData.CatalogueTest;
import ma.clinic.consultation.pdf.PdfData.Checkbox;
import ma.clinic.consultation.pdf.PdfData.LabRequestDoc;
import ma.clinic.consultation.pdf.PdfData.MedicationItem;
import ma.clinic.consultation.pdf.PdfData.Patient;
import ma.clinic.consultation.pdf.PdfData.PrescriptionDoc;
import ma.clinic.consultation.pdf.PdfData.ReportDoc;
import ma.clinic.consultation.service.DefaultCatalogue;
import org.junit.jupiter.api.Test;

class DocumentPdfTest {

    private final Cabinet cabinet = new Cabinet("Cabinet de Diabétologie", "Santé", "Dr. Test", "Diabétologie", null,
            "1 rue Test, Casablanca", "05 00 00 00 00", "cabinet@example.com", null);
    private final Patient patient = new Patient(1L, "PAT-2026-001", "Patient Test", LocalDate.of(1990, 1, 1), "F");

    private List<CatalogueTest> catalogue() {
        List<CatalogueTest> list = new ArrayList<>();
        for (DefaultCatalogue.Entry e : DefaultCatalogue.entries()) {
            list.add(new CatalogueTest(e.code(), e.label(), e.category()));
        }
        return list;
    }

    private LabRequestDoc request(Set<String> selected) {
        return new LabRequestDoc(cabinet, patient, "LAB-1", LocalDate.of(2026, 12, 21), catalogue(), selected, "Routine",
                null, null, false);
    }

    private static boolean isPdf(byte[] bytes) {
        return new String(bytes, 0, 5, StandardCharsets.ISO_8859_1).equals("%PDF-")
                && new String(bytes, bytes.length - 8, 8, StandardCharsets.ISO_8859_1).contains("%%EOF");
    }

    @Test
    void labRequestChecksExactlyTheSelectedTests() {
        Set<String> selected = new LinkedHashSet<>(List.of("GLYCEMIA", "HBA1C", "LDL", "CREATININE", "MICROALBUMINURIA",
                "TSH", "SODIUM"));
        var result = LabRequestPdf.render(request(selected));
        Set<String> checked = result.checkboxes().stream().filter(Checkbox::checked).map(Checkbox::code)
                .collect(Collectors.toSet());
        assertEquals(selected, checked);
        assertEquals(DefaultCatalogue.entries().size(), result.checkboxes().size());
        assertTrue(isPdf(result.pdf()));
    }

    @Test
    void labRequestWithNothingSelectedChecksNothing() {
        var result = LabRequestPdf.render(request(Set.of()));
        assertTrue(result.checkboxes().stream().noneMatch(Checkbox::checked));
    }

    @Test
    void labRequestNeverChecksEverything() {
        var result = LabRequestPdf.render(request(Set.of("HBA1C")));
        assertEquals(1L, result.checkboxes().stream().filter(Checkbox::checked).count());
    }

    @Test
    void aSelectedTestMissingFromTheCatalogueStaysCheckedInOtherTests() {
        var result = LabRequestPdf.render(request(Set.of("OLD_TEST_NOW_INACTIVE")));
        List<Checkbox> checked = result.checkboxes().stream().filter(Checkbox::checked).toList();
        assertEquals(1, checked.size());
        assertEquals("OLD_TEST_NOW_INACTIVE", checked.get(0).code());
    }

    @Test
    void defaultCatalogueHasNoDuplicateCodesOrLabels() {
        Set<String> codes = new LinkedHashSet<>();
        Set<String> labels = new LinkedHashSet<>();
        for (DefaultCatalogue.Entry e : DefaultCatalogue.entries()) {
            assertTrue(codes.add(e.code()), "duplicate code " + e.code());
            assertTrue(labels.add(e.label()), "duplicate label " + e.label());
        }
    }

    @Test
    void prescriptionRendersEveryMedicationOnOnePageOrMore() {
        List<MedicationItem> items = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            items.add(new MedicationItem("Médicament " + i, "10 mg", "Comprimé", null, "1 par jour", null, "1 mois",
                    "30", null));
        }
        var doc = new PrescriptionDoc(cabinet, patient, "ORD-1", LocalDate.of(2026, 12, 21), items, "Conseils", null, false);
        var rendered = PrescriptionPdf.render(doc);
        assertTrue(isPdf(rendered.pdf()));
        assertEquals(1, rendered.pages());
    }

    @Test
    void aLongPrescriptionFlowsOnSeveralPages() {
        List<MedicationItem> items = new ArrayList<>();
        for (int i = 1; i <= 14; i++) {
            items.add(new MedicationItem("Médicament " + i, "10 mg", "Comprimé", "Orale", "1 par jour",
                    "à prendre pendant le repas", "1 mois", "30", "Note"));
        }
        var doc = new PrescriptionDoc(cabinet, patient, "ORD-2", LocalDate.of(2026, 12, 21), items, null, null, false);
        assertTrue(PrescriptionPdf.render(doc).pages() > 1);
    }

    @Test
    void draftDocumentsAreDifferentFromValidatedOnes() {
        var items = List.of(new MedicationItem("A", "1 mg", null, null, "1/j", null, null, null, null));
        byte[] valid = PrescriptionPdf.render(new PrescriptionDoc(cabinet, patient, "O", LocalDate.of(2026, 1, 1), items, null, null, false)).pdf();
        byte[] draft = PrescriptionPdf.render(new PrescriptionDoc(cabinet, patient, "O", LocalDate.of(2026, 1, 1), items, null, null, true)).pdf();
        assertFalse(java.util.Arrays.equals(valid, draft));
    }

    @Test
    void reportWithoutAnyClinicalDataStillRenders() {
        var doc = new ReportDoc(cabinet, patient, "CS-1", LocalDate.of(2026, 12, 21), null, "Contrôle", null, null, null,
                null, null, null, null, null, null, null, null, null, null, null, List.of(), null, null, null, null,
                null, null, null, null, null, null, false);
        assertTrue(isPdf(ConsultationReportPdf.render(doc).pdf()));
    }

    @Test
    void wrapKeepsLinesWithinTheWidthAndKeepsLineBreaks() {
        List<String> lines = SimplePdf.wrap("un deux trois quatre cinq six sept huit neuf dix\nligne deux",
                SimplePdf.Font.REGULAR, 10, 80);
        assertTrue(lines.size() >= 3);
        for (String line : lines) {
            assertTrue(SimplePdf.textWidth(line, SimplePdf.Font.REGULAR, 10) <= 80.5f, line);
        }
        assertEquals("ligne deux", lines.get(lines.size() - 1));
    }

    @Test
    void accentsAndParenthesesAreEscapedSafely() {
        assertEquals("H\\351moglobine \\(HbA1c\\)", SimplePdf.escape("Hémoglobine (HbA1c)"));
    }

    /** No identity is built in: a cabinet with no tagline, address, phone or e-mail still gives valid documents. */
    @Test
    void documentsRenderWithAnUnconfiguredCabinet() {
        Cabinet bare = new Cabinet("Cabinet de diabétologie", null, "Dr. docteur1", null, null, null, null, null, null);
        var lab = new LabRequestDoc(bare, patient, "LAB-1", LocalDate.of(2026, 12, 21), catalogue(), Set.of("HBA1C"),
                "Routine", null, null, false);
        assertTrue(isPdf(LabRequestPdf.render(lab).pdf()));
        var rx = new PrescriptionDoc(bare, patient, "ORD-1", LocalDate.of(2026, 12, 21), List.of(
                new MedicationItem("Metformine 850 mg", null, null, null, null, null, null, null, null)), null, null, false);
        assertTrue(isPdf(PrescriptionPdf.render(rx).pdf()));
    }
}
