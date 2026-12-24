package ma.clinic.patient.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Starting catalogue of common allergies (not an exhaustive medical list). Codes are stable identifiers; to extend
 * the catalogue add a line in {@link #build()}: nothing else depends on the list. Entries flagged "other" let the
 * user type the exact substance.
 */
public final class AllergyCatalogue {

    public record Entry(String code, String label, String category, boolean other) {
    }

    public static final String CAT_MEDICATION = "MEDICAMENTS";
    public static final String CAT_FOOD = "ALIMENTS";
    public static final String CAT_ENVIRONMENT = "ENVIRONNEMENT";
    public static final String CAT_OTHER = "AUTRES";

    private static final Map<String, Entry> BY_CODE = build();

    private AllergyCatalogue() {
    }

    public static List<Entry> entries() {
        return new ArrayList<>(BY_CODE.values());
    }

    public static Entry find(String code) {
        return code == null ? null : BY_CODE.get(code.trim().toUpperCase(java.util.Locale.ROOT));
    }

    private static Map<String, Entry> build() {
        Map<String, Entry> m = new LinkedHashMap<>();
        add(m, "PENICILLIN", "Pénicilline", CAT_MEDICATION, false);
        add(m, "AMOXICILLIN", "Amoxicilline", CAT_MEDICATION, false);
        add(m, "ANTIBIOTIC_OTHER", "Autres antibiotiques", CAT_MEDICATION, true);
        add(m, "ASPIRIN", "Aspirine", CAT_MEDICATION, false);
        add(m, "NSAID", "Ibuprofène et autres anti-inflammatoires", CAT_MEDICATION, false);
        add(m, "SULFONAMIDES", "Sulfamides", CAT_MEDICATION, false);
        add(m, "MEDICATION_OTHER", "Autres médicaments", CAT_MEDICATION, true);
        add(m, "MILK", "Lait et produits laitiers", CAT_FOOD, false);
        add(m, "EGGS", "Œufs", CAT_FOOD, false);
        add(m, "PEANUTS", "Arachides", CAT_FOOD, false);
        add(m, "TREE_NUTS", "Fruits à coque (amandes, noix, etc.)", CAT_FOOD, false);
        add(m, "FISH", "Poisson", CAT_FOOD, false);
        add(m, "SHELLFISH", "Crustacés et fruits de mer", CAT_FOOD, false);
        add(m, "WHEAT", "Blé", CAT_FOOD, false);
        add(m, "SOY", "Soja", CAT_FOOD, false);
        add(m, "SESAME", "Sésame", CAT_FOOD, false);
        add(m, "DUST_MITES", "Acariens", CAT_ENVIRONMENT, false);
        add(m, "POLLEN", "Pollen", CAT_ENVIRONMENT, false);
        add(m, "GRASS", "Herbes", CAT_ENVIRONMENT, false);
        add(m, "MOLD", "Moisissures", CAT_ENVIRONMENT, false);
        add(m, "ANIMAL_DANDER", "Poils ou squames d'animaux", CAT_ENVIRONMENT, false);
        add(m, "LATEX", "Latex", CAT_OTHER, false);
        add(m, "INSECT_VENOM", "Venin d'insectes", CAT_OTHER, false);
        add(m, "OTHER", "Autre allergie connue", CAT_OTHER, true);
        return m;
    }

    private static void add(Map<String, Entry> m, String code, String label, String category, boolean other) {
        m.put(code, new Entry(code, label, category, other));
    }
}
