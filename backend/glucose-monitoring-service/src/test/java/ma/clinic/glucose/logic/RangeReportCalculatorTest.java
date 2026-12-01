package ma.clinic.glucose.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.RecordComponent;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import ma.clinic.glucose.dto.GlucoseDtos.RangeBucketDto;
import ma.clinic.glucose.dto.GlucoseDtos.RangeReportDto;
import ma.clinic.glucose.logic.RangeReportCalculator.Granularity;
import ma.clinic.glucose.logic.RangeReportCalculator.Span;
import ma.clinic.glucose.logic.StatsCalculator.Reading;
import org.junit.jupiter.api.Test;

class RangeReportCalculatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);
    // defaults: critical low 54, low 70, target 70..180, high 250, critical high 300
    private static final Thresholds T = Thresholds.DEFAULTS;

    private static List<Reading> inMonth(LocalDate day, double... values) {
        List<Reading> r = new ArrayList<>();
        for (int i = 0; i < values.length; i++) {
            r.add(new Reading(values[i], day.atTime(7 + i, 0)));
        }
        return r;
    }

    private static RangeReportDto month(List<Reading> readings, int count) {
        return RangeReportCalculator.compute(1L, Granularity.MONTH, count, TODAY, readings, T, null, 5);
    }

    @Test
    void monthsAreCalendarMonthsAndTheLastOneEndsToday() {
        List<Span> spans = RangeReportCalculator.spans(Granularity.MONTH, 3, TODAY);
        assertEquals(new Span(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 31)), spans.get(0));
        assertEquals(new Span(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)), spans.get(1));
        assertEquals(new Span(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1)), spans.get(2));
    }

    @Test
    void fortnightsAndWeeksAreContiguousAndEndToday() {
        List<Span> spans = RangeReportCalculator.spans(Granularity.FORTNIGHT, 3, TODAY);
        assertEquals(TODAY, spans.get(2).to());
        assertEquals(14, spans.get(2).from().until(spans.get(2).to()).getDays() + 1);
        assertEquals(spans.get(0).to().plusDays(1), spans.get(1).from());
        assertEquals(spans.get(1).to().plusDays(1), spans.get(2).from());
        List<Span> weeks = RangeReportCalculator.spans(Granularity.WEEK, 2, TODAY);
        assertEquals(TODAY.minusDays(13), weeks.get(0).from());
    }

    @Test
    void splitsBelowInAndAboveTheTargetOfThePatient() {
        // November: 10 readings -> 1 below, 8 in target (including both limits), 1 above
        List<Reading> r = inMonth(LocalDate.of(2026, 11, 3), 60, 70, 100, 120, 150, 180, 90, 110, 130, 250);
        RangeBucketDto nov = month(r, 2).buckets().get(0);
        assertTrue(nov.sufficient());
        assertEquals(10, nov.count());
        assertEquals(10, nov.percentBelow());
        assertEquals(80, nov.percentInRange());
        assertEquals(10, nov.percentAbove());
    }

    @Test
    void wholePercentagesAlwaysAddUpTo100() {
        // 2 below, 2 in, 2 above out of 6: 33.3 each -> 34 / 33 / 33
        List<Reading> r = inMonth(LocalDate.of(2026, 11, 3), 60, 65, 100, 120, 200, 220);
        RangeBucketDto b = month(r, 2).buckets().get(0);
        assertEquals(100, b.percentBelow() + b.percentInRange() + b.percentAbove());
        for (int[] c : new int[][] {{1, 1, 1}, {1, 0, 6}, {7, 3, 0}, {13, 29, 41}, {0, 5, 0}}) {
            int[] p = RangeReportCalculator.percentages(c[0], c[1], c[2]);
            assertEquals(100, p[0] + p[1] + p[2], Arrays.toString(c));
        }
    }

    @Test
    void aPeriodWithTooFewReadingsShowsNoPercentageAtAll() {
        // 4 readings (< 5): a percentage would reveal them
        RangeBucketDto nov = month(inMonth(LocalDate.of(2026, 11, 3), 60, 100, 120, 250), 2).buckets().get(0);
        assertFalse(nov.sufficient());
        assertEquals(4, nov.count());
        assertNull(nov.percentBelow());
        assertNull(nov.percentInRange());
        assertNull(nov.percentAbove());
        assertFalse(nov.severeLow());
        assertFalse(nov.severeHigh());
    }

    @Test
    void emptyPeriodIsNotSufficientEitherAndReadingsOutsideTheWindowAreIgnored() {
        List<Reading> r = inMonth(LocalDate.of(2026, 5, 3), 100, 100, 100, 100, 100, 100);
        RangeReportDto report = month(r, 3);
        for (RangeBucketDto b : report.buckets()) {
            assertEquals(0, b.count());
            assertFalse(b.sufficient());
        }
        assertEquals(0, report.overall().count());
    }

    @Test
    void severeEpisodesAreFlaggedWithoutRevealingTheValue() {
        List<Reading> r = inMonth(LocalDate.of(2026, 11, 3), 50, 100, 120, 130, 110, 310);
        RangeBucketDto b = month(r, 2).buckets().get(0);
        assertTrue(b.severeLow());
        assertTrue(b.severeHigh());
        List<Reading> calm = inMonth(LocalDate.of(2026, 11, 3), 100, 100, 120, 130, 110, 90);
        RangeBucketDto c = month(calm, 2).buckets().get(0);
        assertFalse(c.severeLow());
        assertFalse(c.severeHigh());
    }

    @Test
    void overallCoversAllShownPeriods() {
        List<Reading> r = new ArrayList<>();
        r.addAll(inMonth(LocalDate.of(2026, 10, 5), 100, 110, 120, 130, 140));      // 5 in target
        r.addAll(inMonth(LocalDate.of(2026, 11, 5), 200, 210, 220, 230, 240));      // 5 above
        RangeReportDto report = month(r, 3);
        assertEquals(10, report.overall().count());
        assertEquals(50, report.overall().percentInRange());
        assertEquals(50, report.overall().percentAbove());
        assertEquals(0, report.overall().percentBelow());
    }

    @Test
    void countIsClampedToTheMaximum() {
        assertEquals(12, month(List.of(), 99).buckets().size());
        assertEquals(1, month(List.of(), 0).buckets().size());
    }

    @Test
    void theReportCannotExposeAnIndividualValue() {
        // privacy rule of the cahier: the doctor never sees a glucose value, average, minimum or maximum
        Set<String> forbidden = Set.of("value", "values", "average", "mean", "minimum", "maximum", "min", "max", "readings", "measurements");
        for (Class<?> type : new Class<?>[] {RangeBucketDto.class, RangeReportDto.class}) {
            for (RecordComponent c : type.getRecordComponents()) {
                assertFalse(forbidden.contains(c.getName().toLowerCase()), type.getSimpleName() + "." + c.getName());
            }
        }
    }
}
