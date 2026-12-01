package ma.clinic.glucose.logic;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import ma.clinic.glucose.dto.GlucoseDtos.RangeBucketDto;
import ma.clinic.glucose.dto.GlucoseDtos.RangeReportDto;
import ma.clinic.glucose.logic.StatsCalculator.Reading;

/**
 * Report for the doctor: for each period (calendar month, 14 days or 7 days) the share of measurements below the
 * target, in the target and above the target of the patient. PRIVACY: the result contains percentages only, never a
 * value, an average, a minimum or a maximum; and a period with fewer than {@code minReadings} measurements shows no
 * percentage at all (with 2 readings, a percentage would reveal them). Pure functions, easy to unit test.
 */
public final class RangeReportCalculator {

    /** Below this number of measurements a period is "not enough data". */
    public static final int MIN_READINGS = 5;

    public enum Granularity {
        WEEK(7, 26),
        FORTNIGHT(14, 26),
        MONTH(0, 12);

        private final int days;
        private final int maxCount;

        Granularity(int days, int maxCount) {
            this.days = days;
            this.maxCount = maxCount;
        }

        public int maxCount() {
            return maxCount;
        }
    }

    private RangeReportCalculator() {
    }

    /** A period of the report, bounds included. The last one ends on {@code today} (it may be incomplete). */
    public record Span(LocalDate from, LocalDate to) {
        boolean contains(LocalDate d) {
            return !d.isBefore(from) && !d.isAfter(to);
        }
    }

    /** The {@code count} periods ending today, oldest first. */
    public static List<Span> spans(Granularity g, int count, LocalDate today) {
        List<Span> spans = new ArrayList<>();
        for (int i = count - 1; i >= 0; i--) {
            if (g == Granularity.MONTH) {
                LocalDate first = today.withDayOfMonth(1).minusMonths(i);
                LocalDate last = i == 0 ? today : first.withDayOfMonth(first.lengthOfMonth());
                spans.add(new Span(first, last));
            } else {
                LocalDate to = today.minusDays((long) g.days * i);
                spans.add(new Span(to.minusDays(g.days - 1L), to));
            }
        }
        return spans;
    }

    public static RangeReportDto compute(Long patientId, Granularity g, int count, LocalDate today,
                                         List<Reading> readings, Thresholds t, LocalDateTime lastMeasurementAt,
                                         int minReadings) {
        int n = Math.max(1, Math.min(count, g.maxCount()));
        List<Span> spans = spans(g, n, today);
        List<Acc> accs = new ArrayList<>();
        for (int i = 0; i < spans.size(); i++) {
            accs.add(new Acc());
        }
        Acc all = new Acc();
        for (Reading r : readings) {
            LocalDate day = r.at().toLocalDate();
            for (int i = 0; i < spans.size(); i++) {
                if (spans.get(i).contains(day)) {
                    accs.get(i).add(r.value(), day, t);
                    all.add(r.value(), day, t);
                    break;
                }
            }
        }
        List<RangeBucketDto> buckets = new ArrayList<>();
        for (int i = 0; i < spans.size(); i++) {
            buckets.add(accs.get(i).toDto(spans.get(i).from(), spans.get(i).to(), minReadings));
        }
        RangeBucketDto overall = all.toDto(spans.get(0).from(), today, minReadings);
        return new RangeReportDto(patientId, g.name(), t.targetMin(), t.targetMax(), minReadings, overall, buckets,
                lastMeasurementAt);
    }

    /**
     * Whole percentages that always add up to 100 (largest remainder), so the three colours of a bar are consistent.
     * Order: below, in target, above.
     */
    static int[] percentages(int below, int in, int above) {
        int total = below + in + above;
        int[] counts = {below, in, above};
        int[] result = new int[3];
        double[] remainder = new double[3];
        int sum = 0;
        for (int i = 0; i < 3; i++) {
            double exact = 100.0 * counts[i] / total;
            result[i] = (int) Math.floor(exact);
            remainder[i] = exact - result[i];
            sum += result[i];
        }
        while (sum < 100) {
            int best = 0;
            for (int i = 1; i < 3; i++) {
                if (remainder[i] > remainder[best]) {
                    best = i;
                }
            }
            result[best]++;
            remainder[best] = -1;
            sum++;
        }
        return result;
    }

    private static final class Acc {
        int below;
        int in;
        int above;
        boolean severeLow;
        boolean severeHigh;
        final Set<LocalDate> days = new HashSet<>();

        void add(double value, LocalDate day, Thresholds t) {
            days.add(day);
            if (value < t.targetMin()) {
                below++;
            } else if (value > t.targetMax()) {
                above++;
            } else {
                in++;
            }
            if (value <= t.criticalLow()) {
                severeLow = true;
            }
            if (value >= t.criticalHigh()) {
                severeHigh = true;
            }
        }

        RangeBucketDto toDto(LocalDate from, LocalDate to, int minReadings) {
            int count = below + in + above;
            if (count < minReadings || count == 0) {
                // not enough data: no percentage and no hint about the values
                return new RangeBucketDto(from, to, count, days.size(), false, null, null, null, false, false);
            }
            int[] p = percentages(below, in, above);
            return new RangeBucketDto(from, to, count, days.size(), true, p[0], p[1], p[2], severeLow, severeHigh);
        }
    }
}
