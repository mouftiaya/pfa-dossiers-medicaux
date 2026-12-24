package ma.clinic.patient.service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Duplicate detection for patient registration (pure logic).
 * <ul>
 *   <li>Same CIN -> BLOCK (the CIN is a genuine unique identifier).</li>
 *   <li>Same first name, last name and date of birth:
 *     <ul>
 *       <li>both CIN present but different -> ALLOW (two different people);</li>
 *       <li>no conflicting identifier and a matching phone or email -> BLOCK (confirmed duplicate);</li>
 *       <li>otherwise (nothing to compare, or phone/email differ) -> WARN: possible duplicate, manual verification.</li>
 *     </ul></li>
 *   <li>Same name but another date of birth -> ALLOW. The name alone is never a criterion.</li>
 * </ul>
 */
public final class DuplicateRules {

    public enum Verdict { ALLOW, WARN, BLOCK }

    public record Person(Long id, String firstName, String lastName, LocalDate dateOfBirth, String cin, String phone,
                         String email) {
    }

    public record Assessment(Verdict verdict, List<Person> matches, String reason) {
    }

    private DuplicateRules() {
    }

    public static Assessment assess(Person candidate, List<Person> sameCinOrSameBirthDate) {
        String cin = normalizeCin(candidate.cin());
        List<Person> blockers = new ArrayList<>();
        List<Person> warnings = new ArrayList<>();
        for (Person p : sameCinOrSameBirthDate) {
            if (candidate.id() != null && candidate.id().equals(p.id())) {
                continue; // the patient itself (update)
            }
            String otherCin = normalizeCin(p.cin());
            if (cin != null && cin.equals(otherCin)) {
                blockers.add(p);
                continue;
            }
            if (!sameName(candidate, p) || !candidate.dateOfBirth().equals(p.dateOfBirth())) {
                continue;
            }
            if (cin != null && otherCin != null) {
                continue; // both have a CIN and they differ: different people
            }
            boolean phoneMatch = same(normalizePhone(candidate.phone()), normalizePhone(p.phone()));
            boolean emailMatch = same(normalizeEmail(candidate.email()), normalizeEmail(p.email()));
            if (phoneMatch || emailMatch) {
                blockers.add(p);
            } else {
                warnings.add(p);
            }
        }
        if (!blockers.isEmpty()) {
            boolean byCin = cin != null && blockers.stream().anyMatch(p -> cin.equals(normalizeCin(p.cin())));
            return new Assessment(Verdict.BLOCK, blockers, byCin
                    ? "Un patient avec ce CIN existe déjà."
                    : "Un patient avec le même nom, la même date de naissance et les mêmes coordonnées existe déjà.");
        }
        if (!warnings.isEmpty()) {
            return new Assessment(Verdict.WARN, warnings,
                    "Un patient de même nom et même date de naissance existe déjà : vérifiez s'il s'agit de la même personne.");
        }
        return new Assessment(Verdict.ALLOW, List.of(), null);
    }

    private static boolean sameName(Person a, Person b) {
        return normalizeName(a.firstName()).equals(normalizeName(b.firstName()))
                && normalizeName(a.lastName()).equals(normalizeName(b.lastName()));
    }

    private static boolean same(String a, String b) {
        return a != null && b != null && a.equals(b);
    }

    /** Case, accents, hyphens and repeated spaces are ignored ("Jean-Marc" = "jean marc", "Hélène" = "helene"). */
    public static String normalizeName(String s) {
        if (s == null) {
            return "";
        }
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.toLowerCase(Locale.ROOT).replaceAll("[-'’]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Upper case without spaces; blank = null (so that "no CIN" never collides in the unique index). */
    public static String normalizeCin(String s) {
        if (s == null) {
            return null;
        }
        String n = s.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        return n.isEmpty() ? null : n;
    }

    /** Digits only, last 9 ("+212 6 12 34 56 78" and "0612345678" are the same number). */
    public static String normalizePhone(String s) {
        if (s == null) {
            return null;
        }
        String d = s.replaceAll("\\D", "");
        if (d.length() < 6) {
            return null;
        }
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    public static String normalizeEmail(String s) {
        return s == null || s.isBlank() ? null : s.trim().toLowerCase(Locale.ROOT);
    }
}
