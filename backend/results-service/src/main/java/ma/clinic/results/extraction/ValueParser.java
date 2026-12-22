package ma.clinic.results.extraction;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ma.clinic.results.model.AnalysisParameter;
import org.springframework.stereotype.Component;

/**
 * Looks in a text for the parameters of the catalogue only (glycemia, HbA1c, ...) and returns their values, with
 * the unit and the laboratory's own reference interval when they are printed after the value on the same line
 * ("Glycémie à jeun   1.15 g/L   0.74 - 1.06", "LDL  1.12 g/L  < 1.60"). Everything else is ignored.
 * Nothing is converted or judged here: the service converts the units and the interpretation compares the value.
 * What could not be read with certainty (no unit, unreadable interval) is reported in {@link Extracted#notes()}.
 *
 * Rule: a parameter name (code, label or alias) followed, within 40 characters on the same line,
 * by a number. Limit: if a range is printed before the value on that line, the assistant corrects it at review. Accents and case are ignored; "1,05" and "1.05" are both accepted.
 */
@Component
public class ValueParser {

    /**
     * What was read for one parameter.
     *
     * @param unit lower-case unit as printed (e.g. "g/l"), null when none was found
     * @param refMin / refMax the laboratory interval as printed (in the printed unit), null when absent or unreadable
     * @param refText the interval as written, for display
     * @param notes uncertainties, in French (shown to the assistant)
     */
    public record Extracted(Double value, String unit, Double refMin, Double refMax, String refText,
                            List<String> notes) {
    }

    private static final Pattern RANGE = Pattern.compile(
            "(\\d+(?:[.,]\\d+)?)\\s*(?:-|–|—|\\s+a\\s+|\\s+to\\s+)\\s*(\\d+(?:[.,]\\d+)?)");
    private static final Pattern UPPER = Pattern.compile("(?:<|≤|<=)\\s*(\\d+(?:[.,]\\d+)?)");
    private static final Pattern LOWER = Pattern.compile("(?:>|≥|>=)\\s*(\\d+(?:[.,]\\d+)?)");
    /** A unit written right after the value: it has a "/" (g/L, mmol/mol...) or is "%". Letters alone ("H") are flags. */
    private static final Pattern UNIT = Pattern.compile("^\\s*([a-zµμ%]+(?:/[a-zµμ]+)?)");

    /** @return parameter id -> value found (first occurrence), only for parameters that were found. */
    public Map<Long, Double> parse(String text, List<AnalysisParameter> catalogue) {
        Map<Long, Double> found = new LinkedHashMap<>();
        parseDetailed(text, catalogue).forEach((id, e) -> found.put(id, e.value()));
        return found;
    }

    /** Same, with the unit and the printed reference interval of each value. */
    public Map<Long, Extracted> parseDetailed(String text, List<AnalysisParameter> catalogue) {
        // Runs of spaces only come from the page layout (columns): collapse them so the 40-character window
        // between a name and its number is not used up by the blank space of a wide table.
        String normalized = normalize(text).replaceAll("[ \\t\\u00a0]+", " ");
        Map<Long, Extracted> found = new LinkedHashMap<>();
        for (AnalysisParameter parameter : catalogue) {
            Extracted extracted = findValue(normalized, namesOf(parameter), parameter);
            if (extracted != null) {
                found.put(parameter.getId(), extracted);
            }
        }
        return found;
    }

    /**
     * All the names of the parameter are first replaced by one marker, so that digits inside a name
     * (the "1" of "HbA1c") are never mistaken for the value: "hemoglobine glyquee (hba1c) : 7.8" becomes "@ (@) : 7.8".
     */
    private Extracted findValue(String text, List<String> names, AnalysisParameter parameter) {
        String marked = text;
        for (String name : names) { // longest first
            String nameRegex = Pattern.quote(name).replace(" ", "\\E\\s+\\Q");
            marked = marked.replaceAll("(?<![a-z0-9])" + nameRegex + "(?![a-z0-9])", "@");
        }
        Matcher matcher = Pattern.compile("@[^0-9\\n]{0,40}(\\d+(?:[.,]\\d+)?)").matcher(marked);
        if (!matcher.find()) {
            return null;
        }
        double value = Double.parseDouble(matcher.group(1).replace(',', '.'));

        // What follows the value on the same line: unit, then the laboratory's reference interval
        int end = matcher.end(1);
        int eol = marked.indexOf('\n', end);
        String rest = marked.substring(end, eol < 0 ? marked.length() : eol);
        List<String> notes = new ArrayList<>();

        String unit = null;
        Matcher unitMatcher = UNIT.matcher(rest);
        if (unitMatcher.find() && (unitMatcher.group(1).contains("/") || unitMatcher.group(1).equals("%"))) {
            unit = unitMatcher.group(1);
            rest = rest.substring(unitMatcher.end());
        } else {
            notes.add("Unité non trouvée sur le document : la valeur est supposée exprimée en " + parameter.getUnit() + ".");
        }

        Double refMin = null;
        Double refMax = null;
        String refText = null;
        Matcher range = RANGE.matcher(rest);
        Matcher upper = UPPER.matcher(rest);
        Matcher lower = LOWER.matcher(rest);
        if (range.find()) {
            double a = number(range.group(1));
            double b = number(range.group(2));
            refText = range.group().trim();
            if (a <= b) {
                refMin = a;
                refMax = b;
            } else {
                notes.add("Intervalle de référence illisible sur le document (« " + refText + " ») : non retenu.");
                refText = null;
            }
        } else if (upper.find()) {
            refMax = number(upper.group(1));
            refText = "< " + upper.group(1);
        } else if (lower.find()) {
            refMin = number(lower.group(1));
            refText = "> " + lower.group(1);
        }
        return new Extracted(value, unit, refMin, refMax, refText, notes);
    }

    private static double number(String s) {
        return Double.parseDouble(s.replace(',', '.'));
    }

    /** All names of a parameter, normalized, longest first (so "glycemie a jeun" is tried before "glycemie"). */
    private List<String> namesOf(AnalysisParameter parameter) {
        String aliases = parameter.getAliases() == null ? "" : parameter.getAliases();
        return Arrays.stream((parameter.getCode() + ";" + parameter.getLabel() + ";" + aliases).split(";"))
                .map(this::normalize)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .sorted(Comparator.comparingInt(String::length).reversed())
                .toList();
    }

    private String normalize(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replace('_', ' ');
    }
}
