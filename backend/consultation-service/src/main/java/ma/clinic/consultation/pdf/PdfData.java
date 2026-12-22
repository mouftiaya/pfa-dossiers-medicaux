package ma.clinic.consultation.pdf;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

/** Plain data given to the three document generators (no entity, no framework: easy to test). */
public final class PdfData {

    private PdfData() {
    }

    /** Header and footer information of the cabinet (configured, never invented in the code). */
    public record Cabinet(String name, String tagline, String doctorName, String specialty, String registrationNumber,
                          String address, String phone, String email, String arabicLine) {
    }

    public record Patient(Long id, String code, String fullName, LocalDate dateOfBirth, String gender) {
    }

    /** Everything is typed by the doctor: nothing is added or suggested by the system. */
    public record MedicationItem(String name, String dosage, String form, String route, String frequency,
                                 String instructions, String duration, String quantity, String notes) {
    }

    public record PrescriptionDoc(Cabinet cabinet, Patient patient, String number, LocalDate date,
                                  List<MedicationItem> items, String additionalInstructions, LocalDate nextAppointment,
                                  boolean draft) {
    }

    /** One entry of the laboratory catalogue, in display order. */
    public record CatalogueTest(String code, String label, String category) {
    }

    public record LabRequestDoc(Cabinet cabinet, Patient patient, String number, LocalDate date,
                                List<CatalogueTest> catalogue, Set<String> selectedCodes, String priority,
                                String clinicalIndication, String additionalInstructions, boolean draft) {
    }

    public record LabValue(String label, String value, String unit, String reference, LocalDate date) {
    }

    public record ReportDoc(Cabinet cabinet, Patient patient, String consultationNumber, LocalDate date,
                            LocalTime time, String reason, String mainComplaint, String diabetesType,
                            String diabetesDuration, String personalHistory, String familyHistory, String allergies,
                            String currentTreatment, Double weightKg, Double heightCm, Double bmi,
                            String bloodPressure, Integer heartRate, Double capillaryGlucoseMgDl,
                            String clinicalObservations, List<LabValue> labValues, String glycemicAssessment,
                            String assessment, String diagnosis, String recommendations, String treatmentInfo,
                            String followUp, LocalDate nextAppointment, String additionalNotes,
                            String prescriptionNumber, String labRequestNumber, boolean draft) {
    }

    /** What was drawn in the checklist of a laboratory request (used by tests and by the API to prove the content). */
    public record Checkbox(String code, String label, boolean checked) {
    }

    public record RenderedLabRequest(byte[] pdf, List<Checkbox> checkboxes, int pages) {
    }

    public record Rendered(byte[] pdf, int pages) {
    }
}
