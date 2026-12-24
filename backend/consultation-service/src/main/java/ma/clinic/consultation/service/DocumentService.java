package ma.clinic.consultation.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import ma.clinic.consultation.client.PatientClient;
import ma.clinic.consultation.client.PatientClient.Identity;
import ma.clinic.consultation.client.ResultsClient;
import ma.clinic.consultation.config.CabinetProperties;
import ma.clinic.consultation.model.Consultation;
import ma.clinic.consultation.model.ConsultationRecord;
import ma.clinic.consultation.model.DocumentStatus;
import ma.clinic.consultation.model.DocumentType;
import ma.clinic.consultation.model.LabPriority;
import ma.clinic.consultation.model.LabRequest;
import ma.clinic.consultation.model.LabRequestItem;
import ma.clinic.consultation.model.LaboratoryTest;
import ma.clinic.consultation.model.MedicalDocument;
import ma.clinic.consultation.model.Prescription;
import ma.clinic.consultation.model.PrescriptionItem;
import ma.clinic.consultation.pdf.ConsultationReportPdf;
import ma.clinic.consultation.pdf.LabRequestPdf;
import ma.clinic.consultation.pdf.PdfData;
import ma.clinic.consultation.pdf.PrescriptionPdf;
import ma.clinic.consultation.repository.LaboratoryTestRepository;
import ma.clinic.consultation.repository.MedicalDocumentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Builds the three PDFs from what the doctor entered and stores the official ones. Each document type has its own
 * builder; a document is generated only when it has content (no empty prescription or laboratory request).
 */
@Service
public class DocumentService {

    private final MedicalDocumentRepository documents;
    private final LaboratoryTestRepository tests;
    private final DocumentStorage storage;
    private final PatientClient patients;
    private final ResultsClient results;
    private final CabinetProperties cabinet;

    public DocumentService(MedicalDocumentRepository documents, LaboratoryTestRepository tests, DocumentStorage storage,
                           PatientClient patients, ResultsClient results, CabinetProperties cabinet) {
        this.documents = documents;
        this.tests = tests;
        this.storage = storage;
        this.patients = patients;
        this.results = results;
        this.cabinet = cabinet;
    }

    // ------------------------------------------------------------------ preview (drafts, never stored)

    /** A PDF with the current content; it carries the DRAFT watermark unless the record is validated. */
    public byte[] preview(Consultation c, ConsultationRecord rec, Prescription rx, LabRequest lab, DocumentType type,
                          String token) {
        boolean draft = rec == null || rec.getStatus() != DocumentStatus.VALIDATED;
        Identity identity = patients.identity(c.getPatientId());
        return switch (type) {
            case PRESCRIPTION -> {
                if (rx == null || rx.getItems().isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no prescription to preview");
                }
                yield PrescriptionPdf.render(prescriptionDoc(identity, rx, draft)).pdf();
            }
            case LAB_REQUEST -> {
                if (lab == null || lab.getItems().isEmpty()) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no laboratory request to preview");
                }
                yield LabRequestPdf.render(labRequestDoc(identity, lab, draft)).pdf();
            }
            case CONSULTATION_REPORT -> ConsultationReportPdf
                    .render(reportDoc(c, rec, identity, rx, lab, draft, token)).pdf();
        };
    }

    // ------------------------------------------------------------------ official generation

    /** Generates and stores the documents that have content. Previous versions are kept and marked superseded. */
    public List<MedicalDocument> generateOfficial(Consultation c, ConsultationRecord rec, Prescription rx, LabRequest lab,
                                                  String user, String token) {
        return generateOfficial(c, rec, rx, lab, user, token, null);
    }

    /** Same, limited to the given types when {@code only} is not null (used to recover missing documents). */
    public List<MedicalDocument> generateOfficial(Consultation c, ConsultationRecord rec, Prescription rx, LabRequest lab,
                                                  String user, String token, Set<DocumentType> only) {
        Identity identity = patients.identity(c.getPatientId());
        Map<DocumentType, byte[]> pdfs = new LinkedHashMap<>();
        pdfs.put(DocumentType.CONSULTATION_REPORT,
                ConsultationReportPdf.render(reportDoc(c, rec, identity, rx, lab, false, token)).pdf());
        if (rx != null && !rx.getItems().isEmpty()) {
            pdfs.put(DocumentType.PRESCRIPTION, PrescriptionPdf.render(prescriptionDoc(identity, rx, false)).pdf());
        }
        if (lab != null && !lab.getItems().isEmpty()) {
            pdfs.put(DocumentType.LAB_REQUEST, LabRequestPdf.render(labRequestDoc(identity, lab, false)).pdf());
        }

        if (only != null) {
            pdfs.keySet().retainAll(only);
        }
        List<String> storedKeys = new ArrayList<>();
        List<MedicalDocument> saved = new ArrayList<>();
        try {
            for (Map.Entry<DocumentType, byte[]> e : pdfs.entrySet()) {
                DocumentType type = e.getKey();
                int version = documents.findFirstByConsultationIdAndTypeOrderByVersionDesc(c.getId(), type)
                        .map(d -> d.getVersion() + 1).orElse(1);
                for (MedicalDocument old : documents.findByConsultationIdAndTypeAndSupersededAtIsNull(c.getId(), type)) {
                    old.setSupersededAt(LocalDateTime.now());
                    documents.save(old);
                }
                String key = storage.store(c.getPatientId(), e.getValue());
                storedKeys.add(key);
                MedicalDocument doc = new MedicalDocument();
                doc.setPatientId(c.getPatientId());
                doc.setConsultationId(c.getId());
                doc.setType(type);
                doc.setFileName(fileName(type, c, rx, lab, rec, version));
                doc.setStorageKey(key);
                doc.setSha256(sha256(e.getValue()));
                doc.setSizeBytes(e.getValue().length);
                doc.setVersion(version);
                doc.setStatus(DocumentStatus.VALIDATED);
                doc.setCreatedBy(user);
                doc.setCreatedAt(LocalDateTime.now());
                saved.add(documents.save(doc));
            }
        } catch (RuntimeException ex) {
            storedKeys.forEach(storage::deleteQuietly);
            throw ex;
        }
        return saved;
    }

    // ------------------------------------------------------------------ data assembly

    /**
     * Header identity. Nothing is hard-coded: the cabinet comes from the configuration (cabinet.* / CABINET_* variables).
     * When no doctor name is configured, the account name of the doctor who wrote the consultation is printed; a
     * contact line that is not configured is simply left out of the document.
     */
    private PdfData.Cabinet cabinetData(String doctorAccount) {
        String doctor = !isBlank(cabinet.getDoctorName()) ? cabinet.getDoctorName().trim()
                : "Dr. " + (isBlank(doctorAccount) ? "" : doctorAccount.trim());
        String name = isBlank(cabinet.getName()) ? "Cabinet de diabétologie" : cabinet.getName().trim();
        return new PdfData.Cabinet(name, blankToNull(cabinet.getTagline()), doctor.trim(),
                blankToNull(cabinet.getSpecialty()), blankToNull(cabinet.getRegistrationNumber()),
                blankToNull(cabinet.getAddress()), blankToNull(cabinet.getPhone()), blankToNull(cabinet.getEmail()),
                blankToNull(cabinet.getArabicLine()));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private static PdfData.Patient patientData(Identity i) {
        return new PdfData.Patient(i.id(), i.code(), i.fullName(), i.dateOfBirth(), i.gender());
    }

    private PdfData.PrescriptionDoc prescriptionDoc(Identity identity, Prescription rx, boolean draft) {
        List<PdfData.MedicationItem> items = new ArrayList<>();
        for (PrescriptionItem i : rx.getItems()) {
            items.add(new PdfData.MedicationItem(i.getMedicationName(), i.getDosage(), i.getPharmaceuticalForm(),
                    i.getRoute(), i.getFrequency(), i.getInstructions(), i.getDuration(), i.getQuantity(), i.getNotes()));
        }
        LocalDate date = rx.getValidatedAt() == null ? LocalDate.now() : rx.getValidatedAt().toLocalDate();
        return new PdfData.PrescriptionDoc(cabinetData(rx.getCreatedBy()), patientData(identity), rx.getNumber(), date, items,
                rx.getAdditionalInstructions(), rx.getNextAppointment(), draft);
    }

    /** The full catalogue (active tests plus any selected test that was deactivated since) with the doctor's selection. */
    private PdfData.LabRequestDoc labRequestDoc(Identity identity, LabRequest lab, boolean draft) {
        Map<String, LaboratoryTest> catalogue = new LinkedHashMap<>();
        for (LaboratoryTest t : tests.findByActiveTrueOrderByCategoryOrderAscTestOrderAscLabelAsc()) {
            catalogue.put(t.getCode(), t);
        }
        Set<String> selected = new LinkedHashSet<>();
        for (LabRequestItem item : lab.getItems()) {
            catalogue.putIfAbsent(item.getTest().getCode(), item.getTest());
            selected.add(item.getTest().getCode());
        }
        List<PdfData.CatalogueTest> list = catalogue.values().stream()
                .sorted(Comparator.comparingInt(LaboratoryTest::getCategoryOrder)
                        .thenComparingInt(LaboratoryTest::getTestOrder).thenComparing(LaboratoryTest::getLabel))
                .map(t -> new PdfData.CatalogueTest(t.getCode(), t.getLabel(), t.getCategory())).toList();
        LocalDate date = lab.getValidatedAt() == null ? LocalDate.now() : lab.getValidatedAt().toLocalDate();
        return new PdfData.LabRequestDoc(cabinetData(lab.getCreatedBy()), patientData(identity), lab.getNumber(), date, list, selected,
                priorityLabel(lab.getPriority()), lab.getClinicalIndication(), lab.getAdditionalInstructions(), draft);
    }

    private PdfData.ReportDoc reportDoc(Consultation c, ConsultationRecord rec, Identity identity, Prescription rx,
                                        LabRequest lab, boolean draft, String token) {
        ConsultationRecord r = rec == null ? new ConsultationRecord() : rec;
        List<PdfData.LabValue> labValues = token == null ? List.of()
                : LabSummary.latestValidated(results.validatedValues(c.getPatientId(), token));
        boolean hasRx = rx != null && !rx.getItems().isEmpty();
        boolean hasLab = lab != null && !lab.getItems().isEmpty();
        String reason = c.getReason();
        return new PdfData.ReportDoc(cabinetData(c.getCreatedBy()), patientData(identity), r.getConsultationNumber(),
                c.getConsultationDate(), c.getAppointmentTime(), reason, r.getMainComplaint(),
                firstNonBlank(r.getDiabetesType(), identity.diabetesType()), r.getDiabetesDuration(),
                r.getPersonalHistory(), r.getFamilyHistory(), firstNonBlank(r.getAllergies(), identity.allergies()),
                r.getCurrentTreatment(), r.getWeightKg(), r.getHeightCm(), r.getBmi(), r.getBloodPressure(),
                r.getHeartRate(), r.getCapillaryGlucoseMgDl(), r.getClinicalObservations(), labValues,
                r.getGlycemicAssessment(), r.getAssessment(), firstNonBlank(r.getConclusion(), c.getDiagnosis()),
                r.getRecommendations(), r.getTreatmentInstructions(), r.getFollowUp(),
                r.getNextAppointment() != null ? r.getNextAppointment() : c.getFollowUpDate(), r.getAdditionalNotes(),
                hasRx ? rx.getNumber() : null, hasLab ? lab.getNumber() : null, draft);
    }

    private static String priorityLabel(LabPriority p) {
        if (p == null) {
            return null;
        }
        return p == LabPriority.URGENT ? "Urgent" : "Routine";
    }

    private static String fileName(DocumentType type, Consultation c, Prescription rx, LabRequest lab,
                                   ConsultationRecord rec, int version) {
        String base = switch (type) {
            case PRESCRIPTION -> "ordonnance-" + (rx == null ? c.getId() : rx.getNumber());
            case LAB_REQUEST -> "demande-analyses-" + (lab == null ? c.getId() : lab.getNumber());
            case CONSULTATION_REPORT -> "compte-rendu-" + (rec == null || rec.getConsultationNumber() == null
                    ? c.getId() : rec.getConsultationNumber());
        };
        return base + "-v" + version + ".pdf";
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static String sha256(byte[] data) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

}
