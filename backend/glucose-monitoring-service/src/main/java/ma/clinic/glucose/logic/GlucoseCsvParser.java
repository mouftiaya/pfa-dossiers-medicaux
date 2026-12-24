package ma.clinic.glucose.logic;

import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import ma.clinic.glucose.model.MeasureContext;

/**
 * Reads a CSV exported from a glucose meter or an app (or written by hand) into measurements. Pure logic, no
 * Spring. It accepts ; , or tab separators, an optional header row, dates written day first (31/12/2026 or
 * 31-12-2026) or year first (2026-12-31), mg/dL or mmol/L (converted to mg/dL).
 *
 * Without a header the columns are: date, [time], value, [moment], [note].
 * With a header the columns are found by name (date / heure / glycémie or valeur / unité / moment / remarque).
 */
public final class GlucoseCsvParser {

    public static final int MAX_ROWS = 5000;
    private static final double MMOL_TO_MGDL = 18.016;
    private static final Pattern DATE = Pattern.compile(
            "(\\d{1,4})[/.\\-](\\d{1,2})[/.\\-](\\d{1,4})(?:[ T]+(\\d{1,2})[:hH](\\d{2})(?::\\d{2})?)?");
    private static final Pattern TIME = Pattern.compile("^(\\d{1,2})[:hH](\\d{2})(?::\\d{2})?$");

    private GlucoseCsvParser() {
    }

    public record Row(int line, double valueMgDl, LocalDateTime at, MeasureContext context, String note) {
    }

    /** rows: understood lines; errors: lines that could not be understood ("Ligne 4 : ..."). */
    public record Parsed(List<Row> rows, List<String> errors) {
    }

    public static Parsed parse(String content) {
        List<Row> rows = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        if (content == null) {
            return new Parsed(rows, errors);
        }
        String text = content.startsWith("﻿") ? content.substring(1) : content;
        String[] lines = text.split("\\r?\\n");
        char delimiter = detectDelimiter(lines);

        int first = 0;
        while (first < lines.length && lines[first].isBlank()) {
            first++;
        }
        if (first >= lines.length) {
            return new Parsed(rows, errors);
        }
        Columns columns = null;
        List<String> firstCells = split(lines[first], delimiter);
        if (isHeader(firstCells)) {
            columns = Columns.fromHeader(firstCells);
            first++;
        }

        int dataLines = 0;
        for (int i = first; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            if (++dataLines > MAX_ROWS) {
                errors.add("Le fichier dépasse " + MAX_ROWS + " lignes : les lignes suivantes sont ignorées.");
                break;
            }
            int lineNumber = i + 1;
            try {
                rows.add(parseLine(lineNumber, split(lines[i], delimiter), columns));
            } catch (IllegalArgumentException e) {
                errors.add("Ligne " + lineNumber + " : " + e.getMessage());
            }
        }
        return new Parsed(rows, errors);
    }

    // ------------------------------------------------------------------ line

    private static Row parseLine(int line, List<String> cells, Columns c) {
        int dateCol;
        int timeCol;
        int valueCol;
        int unitCol = -1;
        int contextCol = -1;
        int noteCol = -1;
        boolean mmolHeader = false;
        if (c != null) {
            dateCol = c.date;
            timeCol = c.time;
            valueCol = c.value;
            unitCol = c.unit;
            contextCol = c.context;
            noteCol = c.note;
            mmolHeader = c.valueIsMmol;
            if (dateCol < 0 || valueCol < 0) {
                throw new IllegalArgumentException("colonnes date ou glycémie introuvables dans l'en-tête");
            }
        } else {
            dateCol = 0;
            boolean hasTime = cells.size() > 1 && TIME.matcher(cells.get(1).trim()).matches();
            timeCol = hasTime ? 1 : -1;
            valueCol = hasTime ? 2 : 1;
            contextCol = valueCol + 1;
            noteCol = valueCol + 2;
        }

        LocalDateTime at = parseDateTime(cell(cells, dateCol), timeCol >= 0 ? cell(cells, timeCol) : null);
        String rawValue = cell(cells, valueCol);
        boolean mmol = mmolHeader || normalize(rawValue).contains("mmol") || normalize(cell(cells, unitCol)).contains("mmol");
        double value = parseValue(rawValue);
        // No unit given and a value below 35: no one measures 6 mg/dL, so it is mmol/L (normal range 4 - 7)
        if (!mmol && value > 0 && value < 35) {
            mmol = true;
        }
        if (mmol) {
            value = Math.round(value * MMOL_TO_MGDL * 10.0) / 10.0;
        }
        MeasureContext context = parseContext(cell(cells, contextCol));
        if (context == null) {
            context = inferContext(at);
        }
        String note = cell(cells, noteCol);
        return new Row(line, value, at, context, note.isBlank() ? null : (note.length() > 500 ? note.substring(0, 500) : note));
    }

    static LocalDateTime parseDateTime(String dateText, String timeText) {
        Matcher m = DATE.matcher(dateText.trim());
        if (!m.matches()) {
            throw new IllegalArgumentException("date illisible (« " + dateText.trim() + " »)");
        }
        int a = Integer.parseInt(m.group(1));
        int b = Integer.parseInt(m.group(2));
        int cc = Integer.parseInt(m.group(3));
        int year;
        int month;
        int day;
        if (m.group(1).length() == 4) {
            year = a;
            month = b;
            day = cc;
        } else if (m.group(3).length() == 4) {
            day = a;
            month = b;
            year = cc;
        } else {
            throw new IllegalArgumentException("année sur 4 chiffres attendue (« " + dateText.trim() + " »)");
        }
        String hour = m.group(4);
        String minute = m.group(5);
        if (hour == null && timeText != null && !timeText.isBlank()) {
            Matcher t = TIME.matcher(timeText.trim());
            if (!t.matches()) {
                throw new IllegalArgumentException("heure illisible (« " + timeText.trim() + " »)");
            }
            hour = t.group(1);
            minute = t.group(2);
        }
        if (hour == null) {
            throw new IllegalArgumentException("heure manquante");
        }
        try {
            return LocalDateTime.of(year, month, day, Integer.parseInt(hour), Integer.parseInt(minute));
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("date ou heure impossible (« " + dateText.trim() + " »)");
        }
    }

    static double parseValue(String raw) {
        String cleaned = raw.trim().replace(',', '.').replaceAll("[^0-9.\\-]", "");
        if (cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("-")) {
            throw new IllegalArgumentException("glycémie illisible (« " + raw.trim() + " »)");
        }
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("glycémie illisible (« " + raw.trim() + " »)");
        }
    }

    static MeasureContext parseContext(String raw) {
        String s = normalize(raw);
        if (s.isBlank()) {
            return null;
        }
        if (s.contains("jeun") || s.contains("fast")) {
            return MeasureContext.FASTING;
        }
        if (s.contains("avant") || s.contains("before") || s.startsWith("pre")) {
            return MeasureContext.BEFORE_MEAL;
        }
        if (s.contains("apres") || s.contains("after") || s.startsWith("post")) {
            return MeasureContext.AFTER_MEAL;
        }
        if (s.contains("coucher") || s.contains("bed") || s.contains("nuit") || s.contains("night")) {
            return MeasureContext.BEDTIME;
        }
        return null;
    }

    /** When the file gives no moment: early morning = fasting, late evening = bedtime, otherwise before a meal. */
    static MeasureContext inferContext(LocalDateTime at) {
        int hour = at.getHour();
        if (hour < 9) {
            return MeasureContext.FASTING;
        }
        if (hour >= 21) {
            return MeasureContext.BEDTIME;
        }
        return MeasureContext.BEFORE_MEAL;
    }

    // ------------------------------------------------------------------ structure

    private static final class Columns {
        int date = -1;
        int time = -1;
        int value = -1;
        int unit = -1;
        int context = -1;
        int note = -1;
        boolean valueIsMmol;

        static Columns fromHeader(List<String> header) {
            Columns c = new Columns();
            for (int i = 0; i < header.size(); i++) {
                String h = normalize(header.get(i));
                if (c.date < 0 && (h.contains("date") || h.contains("horodatage") || h.contains("timestamp"))) {
                    c.date = i;
                } else if (c.time < 0 && (h.contains("heure") || h.equals("time"))) {
                    c.time = i;
                } else if (c.unit < 0 && (h.equals("unite") || h.equals("unit"))) {
                    c.unit = i;
                } else if (c.context < 0 && (h.contains("moment") || h.contains("context") || h.contains("repas"))) {
                    c.context = i;
                } else if (c.note < 0 && (h.contains("note") || h.contains("remarque") || h.contains("comment"))) {
                    c.note = i;
                } else if (c.value < 0 && (h.contains("glyc") || h.contains("gluc") || h.contains("valeur")
                        || h.contains("value") || h.contains("resultat") || h.contains("mg/dl") || h.contains("mmol"))) {
                    c.value = i;
                    c.valueIsMmol = h.contains("mmol");
                }
            }
            return c;
        }
    }

    /** A header row is a first line in which no cell is a date. */
    private static boolean isHeader(List<String> cells) {
        for (String cell : cells) {
            if (DATE.matcher(cell.trim()).matches()) {
                return false;
            }
        }
        return true;
    }

    private static char detectDelimiter(String[] lines) {
        for (String line : lines) {
            if (line.isBlank()) {
                continue;
            }
            long semi = line.chars().filter(ch -> ch == ';').count();
            long tab = line.chars().filter(ch -> ch == '\t').count();
            long comma = line.chars().filter(ch -> ch == ',').count();
            if (semi >= tab && semi >= comma && semi > 0) {
                return ';';
            }
            if (tab >= comma && tab > 0) {
                return '\t';
            }
            return ',';
        }
        return ',';
    }

    /** Splits on the delimiter, honouring "quoted" cells. */
    static List<String> split(String line, char delimiter) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                quoted = !quoted;
            } else if (ch == delimiter && !quoted) {
                cells.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString().trim());
        return cells;
    }

    private static String cell(List<String> cells, int index) {
        return index >= 0 && index < cells.size() ? cells.get(index) : "";
    }

    private static String normalize(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return n.toLowerCase(java.util.Locale.ROOT).trim();
    }
}
