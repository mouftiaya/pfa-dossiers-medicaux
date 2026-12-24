package ma.clinic.results.interpretation;

import java.util.Locale;

public enum Sex {
    F,
    M;

    /** "F", "femme", "Female" -> F ; "M", "homme", "male" -> M ; anything else -> null (unknown, never guessed). */
    public static Sex parse(String text) {
        if (text == null) {
            return null;
        }
        String t = text.trim().toLowerCase(Locale.ROOT);
        if (t.equals("f") || t.startsWith("fem") || t.equals("woman")) {
            return F;
        }
        if (t.equals("m") || t.equals("h") || t.startsWith("hom") || t.equals("male") || t.equals("man")) {
            return M;
        }
        return null;
    }
}
