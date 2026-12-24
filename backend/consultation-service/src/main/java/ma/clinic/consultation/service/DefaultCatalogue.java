package ma.clinic.consultation.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Initial laboratory catalogue of the diabetology cabinet (the administrator can add, rename or deactivate entries
 * afterwards). Codes of tests that the results service also knows (HBA1C, GLYCEMIA, LDL, ...) are the same, so that
 * a requested test and its extracted result can be matched. Each test is defined once: microalbuminuria is listed
 * under DIABÉTOLOGIE only, even though it is also used to follow the kidneys.
 */
public final class DefaultCatalogue {

    public record Entry(String code, String label, String category, int categoryOrder, int testOrder) {
    }

    private DefaultCatalogue() {
    }

    public static List<Entry> entries() {
        List<Entry> list = new ArrayList<>();
        int c = 0;
        c++;
        add(list, c, "HÉMATOLOGIE", "NFS", "NFS", "HEMOGLOBIN", "Hémoglobine", "HEMATOCRIT", "Hématocrite",
                "PLATELETS", "Plaquettes", "FERRITIN", "Ferritine", "CRP", "CRP");
        c++;
        add(list, c, "DIABÉTOLOGIE", "GLYCEMIA", "Glycémie à jeun", "GLYCEMIA_POSTPRANDIAL", "Glycémie postprandiale",
                "HBA1C", "Hémoglobine glyquée (HbA1c)", "EAG", "Glycémie moyenne estimée",
                "MICROALBUMINURIA", "Microalbuminurie", "ACR", "Rapport albumine/créatinine urinaire");
        c++;
        add(list, c, "BILAN LIPIDIQUE", "CHOL_TOTAL", "Cholestérol total", "HDL", "HDL cholestérol", "LDL",
                "LDL cholestérol", "TRIGLYCERIDES", "Triglycérides");
        c++;
        add(list, c, "FONCTION RÉNALE", "UREA", "Urée", "CREATININE", "Créatinine", "EGFR", "DFG estimé");
        c++;
        add(list, c, "IONOGRAMME", "SODIUM", "Sodium (Na+)", "POTASSIUM", "Potassium (K+)", "CALCIUM", "Calcium",
                "PHOSPHORUS", "Phosphore", "MAGNESIUM", "Magnésium");
        c++;
        add(list, c, "BILAN HÉPATIQUE", "ASAT", "ASAT", "ALAT", "ALAT", "GGT", "Gamma GT", "ALP",
                "Phosphatases alcalines", "BILIRUBIN", "Bilirubine");
        c++;
        add(list, c, "AUTRES ANALYSES", "URIC_ACID", "Acide urique", "TSH", "TSH");
        return list;
    }

    private static void add(List<Entry> list, int categoryOrder, String category, String... codeAndLabel) {
        int order = 0;
        for (int i = 0; i < codeAndLabel.length; i += 2) {
            list.add(new Entry(codeAndLabel[i], codeAndLabel[i + 1], category, categoryOrder, ++order));
        }
    }
}
