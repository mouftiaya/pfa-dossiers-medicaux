package ma.clinic.consultation.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ma.clinic.consultation.pdf.PdfData.LabValue;

/** Picks, for the report, the latest VALIDATED value of each parameter. Pure logic. */
public final class LabSummary {

    /** One value of one result as returned by results-service (reduced to what the report needs). */
    public record Input(String code, String label, String unit, Double refMin, Double refMax, Double value,
                        LocalDate date, boolean validated) {
    }

    private LabSummary() {
    }

    public static List<LabValue> latestValidated(List<Input> inputs) {
        Map<String, Input> latest = new LinkedHashMap<>();
        for (Input in : inputs) {
            if (!in.validated() || in.value() == null || in.code() == null) {
                continue;
            }
            Input current = latest.get(in.code());
            if (current == null || (in.date() != null && (current.date() == null || in.date().isAfter(current.date())))) {
                latest.put(in.code(), in);
            }
        }
        List<LabValue> out = new ArrayList<>();
        latest.values().stream().sorted(Comparator.comparing(i -> i.label() == null ? i.code() : i.label()))
                .forEach(i -> out.add(new LabValue(i.label() == null ? i.code() : i.label(), format(i.value()),
                        i.unit(), reference(i.refMin(), i.refMax()), i.date())));
        return out;
    }

    static String format(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    static String reference(Double min, Double max) {
        if (min != null && max != null) {
            return format(min) + " - " + format(max);
        }
        if (max != null) {
            return "< " + format(max);
        }
        if (min != null) {
            return "> " + format(min);
        }
        return "";
    }
}
