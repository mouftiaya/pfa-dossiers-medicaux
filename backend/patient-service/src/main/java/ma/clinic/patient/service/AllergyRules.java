package ma.clinic.patient.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Validation and normalisation of the allergies sent with a patient. Pure logic (no Spring) so it can be tested.
 * Nothing is ever assigned automatically: the list is exactly what the user selected.
 */
public final class AllergyRules {

    public static final int MAX_ENTRIES = 30;
    public static final Set<String> SEVERITIES = Set.of("MILD", "MODERATE", "SEVERE");

    /** As received from the client. */
    public record Input(String code, String name, String reaction, String severity, Boolean confirmed) {
    }

    /** Validated entry ready to be stored. */
    public record Clean(String code, String name, String category, String reaction, String severity,
                        boolean confirmed) {
    }

    public record Result(String status, List<Clean> entries, String summary) {
    }

    public static final String UNKNOWN = "UNKNOWN";        // information not yet collected
    public static final String NONE_KNOWN = "NONE_KNOWN";  // explicitly: no known allergy
    public static final String KNOWN = "KNOWN";

    private AllergyRules() {
    }

    /**
     * @param requestedStatus UNKNOWN, NONE_KNOWN, KNOWN or null (= nothing stated)
     * @throws IllegalArgumentException with a user-readable message when the input is inconsistent
     */
    public static Result normalize(String requestedStatus, List<Input> inputs) {
        String status = requestedStatus == null || requestedStatus.isBlank() ? null
                : requestedStatus.trim().toUpperCase(Locale.ROOT);
        if (status != null && !Set.of(UNKNOWN, NONE_KNOWN, KNOWN).contains(status)) {
            throw new IllegalArgumentException("Statut d'allergie invalide : " + requestedStatus);
        }
        List<Input> list = inputs == null ? List.of() : inputs;
        if (list.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("Trop d'allergies (maximum " + MAX_ENTRIES + ")");
        }
        List<Clean> cleaned = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Input in : list) {
            Clean c = clean(in);
            String key = c.code() != null && !isOther(c.code()) ? c.code() : "NAME:" + c.name().toLowerCase(Locale.ROOT);
            if (seen.add(key)) {
                cleaned.add(c);
            }
        }
        if (!cleaned.isEmpty()) {
            if (NONE_KNOWN.equals(status)) {
                throw new IllegalArgumentException(
                        "Des allergies sont sélectionnées : le statut « aucune allergie connue » est contradictoire");
            }
            status = KNOWN;
        } else if (KNOWN.equals(status)) {
            throw new IllegalArgumentException("Le statut « allergies connues » demande au moins une allergie");
        } else if (status == null) {
            status = UNKNOWN;
        }
        StringBuilder summary = new StringBuilder();
        for (Clean c : cleaned) {
            if (summary.length() > 0) {
                summary.append(", ");
            }
            summary.append(c.name());
        }
        String text = summary.length() > 1000 ? summary.substring(0, 1000) : summary.toString();
        return new Result(status, cleaned, text);
    }

    private static boolean isOther(String code) {
        AllergyCatalogue.Entry e = AllergyCatalogue.find(code);
        return e != null && e.other();
    }

    private static Clean clean(Input in) {
        if (in == null) {
            throw new IllegalArgumentException("Allergie vide");
        }
        String typed = trim(in.name());
        AllergyCatalogue.Entry known = AllergyCatalogue.find(in.code());
        String code;
        String name;
        String category;
        if (known == null) { // custom allergy: "Autre" with a free text
            if (typed == null) {
                throw new IllegalArgumentException("Précisez le nom de l'allergie (option « Autre »)");
            }
            code = null;
            name = typed;
            category = AllergyCatalogue.CAT_OTHER;
        } else {
            code = known.code();
            category = known.category();
            if (known.other()) {
                if (typed == null && known.code().equals("OTHER")) {
                    throw new IllegalArgumentException("Précisez le nom de l'allergie (option « Autre »)");
                }
                // the generic "Autre" is replaced by what the user typed; "Autres antibiotiques" keeps its label
                name = typed == null ? known.label()
                        : known.code().equals("OTHER") ? typed : known.label() + " : " + typed;
            } else {
                name = known.label();
            }
        }
        if (name.length() > 150) {
            throw new IllegalArgumentException("Nom d'allergie trop long (150 caractères maximum)");
        }
        String reaction = trim(in.reaction());
        if (reaction != null && reaction.length() > 200) {
            throw new IllegalArgumentException("Réaction trop longue (200 caractères maximum)");
        }
        String severity = trim(in.severity());
        if (severity != null) {
            severity = severity.toUpperCase(Locale.ROOT);
            if (!SEVERITIES.contains(severity)) {
                throw new IllegalArgumentException("Gravité invalide : " + in.severity());
            }
        }
        return new Clean(code, name, category, reaction, severity, Boolean.TRUE.equals(in.confirmed()));
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
