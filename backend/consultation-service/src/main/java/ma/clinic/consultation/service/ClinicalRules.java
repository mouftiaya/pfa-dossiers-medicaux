package ma.clinic.consultation.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ma.clinic.consultation.model.DocumentStatus;

/** Pure business rules of the clinical workflow (no database, no clock): easy to unit test. */
public final class ClinicalRules {

    private ClinicalRules() {
    }

    /** Body mass index from weight (kg) and height (cm), rounded to one decimal; null when it cannot be computed. */
    public static Double bmi(Double weightKg, Double heightCm) {
        if (weightKg == null || heightCm == null || weightKg <= 0 || heightCm <= 0) {
            return null;
        }
        double m = heightCm / 100.0;
        return Math.round(weightKg / (m * m) * 10.0) / 10.0;
    }

    /** Document / record numbers: PREFIX-YEAR-000123 (the id makes them unique and stable). */
    public static String number(String prefix, int year, Long id) {
        return String.format(Locale.ROOT, "%s-%d-%06d", prefix, year, id);
    }

    /** Patient code printed on documents: PAT-YEAR-045 (year of registration). */
    public static String patientCode(int year, Long id) {
        return String.format(Locale.ROOT, "PAT-%d-%03d", year, id);
    }

    /** What stops a consultation from being validated (empty list = it can be validated). */
    public static List<String> validationProblems(DocumentStatus recordStatus, boolean consultationCancelled,
                                                  String reason, boolean hasPrescription, int medicationsWithName,
                                                  int medicationsTotal, boolean hasLabRequest, int selectedTests) {
        List<String> problems = new ArrayList<>();
        if (consultationCancelled) {
            problems.add("A cancelled consultation cannot be validated");
        }
        if (recordStatus == DocumentStatus.VALIDATED) {
            problems.add("The consultation is already validated (use the amendment process to correct it)");
        }
        if (reason == null || reason.isBlank()) {
            problems.add("The reason for consultation is required");
        }
        if (hasPrescription && medicationsTotal > 0 && medicationsWithName < medicationsTotal) {
            problems.add("Every medication line needs a name");
        }
        if (hasLabRequest && selectedTests == 0) {
            // an empty request is simply ignored (no document), it is not an error
            return problems;
        }
        return problems;
    }

    /** Clinical content can only change while the record is a draft. */
    public static boolean isEditable(DocumentStatus status) {
        return status == null || status == DocumentStatus.DRAFT;
    }

    /** Which documents a validation produces: the report always, the others only when they have content. */
    public static List<String> documentsToGenerate(int medications, int selectedTests) {
        List<String> docs = new ArrayList<>();
        docs.add("CONSULTATION_REPORT");
        if (medications > 0) {
            docs.add("PRESCRIPTION");
        }
        if (selectedTests > 0) {
            docs.add("LAB_REQUEST");
        }
        return docs;
    }

    /** Age in whole years at a date (used for display only). */
    public static int ageAt(LocalDate birth, LocalDate at) {
        return java.time.Period.between(birth, at).getYears();
    }

    /** The documents a validated consultation must have: the report always, the others only with content. */
    public static java.util.List<ma.clinic.consultation.model.DocumentType> expectedTypes(int medications, int tests) {
        java.util.List<ma.clinic.consultation.model.DocumentType> t = new java.util.ArrayList<>();
        t.add(ma.clinic.consultation.model.DocumentType.CONSULTATION_REPORT);
        if (medications > 0) {
            t.add(ma.clinic.consultation.model.DocumentType.PRESCRIPTION);
        }
        if (tests > 0) {
            t.add(ma.clinic.consultation.model.DocumentType.LAB_REQUEST);
        }
        return t;
    }
}
