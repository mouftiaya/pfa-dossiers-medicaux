package ma.clinic.consultation.pdf;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

/**
 * A very small PDF writer with no dependency: A4 pages, the four standard Helvetica fonts (Windows-1252, so French
 * accents work), rectangles, rounded rectangles, lines, circles, bezier paths, transparency and rotated text.
 *
 * Coordinates are in points, origin at the TOP-LEFT of the page, y grows downwards (easier to lay out a document).
 * Colours are 0xRRGGBB integers; -1 means "none".
 *
 * Why not a library: the three medical documents only need simple drawing, and this keeps the module free of extra
 * dependencies (and lets the layout be unit tested without any framework).
 */
public final class SimplePdf {

    public static final float WIDTH = 595.28f;
    public static final float HEIGHT = 841.89f;

    private static final Charset CP1252 = Charset.forName("windows-1252");

    public enum Font {
        REGULAR("F1", FontMetrics.HELV),
        BOLD("F2", FontMetrics.HELV_B),
        ITALIC("F3", FontMetrics.HELV_I),
        BOLD_ITALIC("F4", FontMetrics.HELV_BI);

        final String resource;
        final int[] widths;

        Font(String resource, int[] widths) {
            this.resource = resource;
            this.widths = widths;
        }
    }

    private final List<Page> pages = new ArrayList<>();
    private String title = "Document";

    public SimplePdf title(String value) {
        this.title = value == null ? "Document" : value;
        return this;
    }

    public Page addPage() {
        Page page = new Page();
        pages.add(page);
        return page;
    }

    public int pageCount() {
        return pages.size();
    }

    // ------------------------------------------------------------------ text measurement

    /** Width in points of a text drawn with the given font and size. */
    public static float textWidth(String text, Font font, float size) {
        if (text == null) {
            return 0;
        }
        byte[] bytes = text.getBytes(CP1252);
        int total = 0;
        for (byte b : bytes) {
            total += font.widths[b & 0xFF];
        }
        return total * size / 1000f;
    }

    /** Splits a text in lines no wider than maxWidth (explicit line breaks are kept). Never returns an empty list. */
    public static List<String> wrap(String text, Font font, float size, float maxWidth) {
        List<String> lines = new ArrayList<>();
        String source = text == null ? "" : text.replace("\r", "");
        for (String paragraph : source.split("\n", -1)) {
            if (paragraph.isBlank()) {
                lines.add("");
                continue;
            }
            StringBuilder current = new StringBuilder();
            for (String word : paragraph.trim().split("\\s+")) {
                String candidate = current.length() == 0 ? word : current + " " + word;
                if (textWidth(candidate, font, size) <= maxWidth) {
                    current.setLength(0);
                    current.append(candidate);
                    continue;
                }
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                String rest = word;
                while (textWidth(rest, font, size) > maxWidth && rest.length() > 1) { // a single very long word
                    int cut = rest.length() - 1;
                    while (cut > 1 && textWidth(rest.substring(0, cut), font, size) > maxWidth) {
                        cut--;
                    }
                    lines.add(rest.substring(0, cut));
                    rest = rest.substring(cut);
                }
                current.append(rest);
            }
            lines.add(current.toString());
        }
        return lines;
    }

    // ------------------------------------------------------------------ output

    public byte[] toBytes() {
        if (pages.isEmpty()) {
            addPage();
        }
        try {
            return write();
        } catch (IOException e) {
            throw new IllegalStateException("PDF generation failed", e);
        }
    }

    private byte[] write() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        // object numbers: 1 catalog, 2 pages, 3..6 fonts, 7 info, then (content, page) pairs
        int firstPageObject = 8;
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < pages.size(); i++) {
            kids.append(firstPageObject + i * 2 + 1).append(" 0 R ");
        }
        out.write("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n".getBytes(StandardCharsets.ISO_8859_1));

        object(out, offsets, 1, "<< /Type /Catalog /Pages 2 0 R >>");
        object(out, offsets, 2, "<< /Type /Pages /Kids [" + kids + "] /Count " + pages.size() + " >>");
        String[] fontNames = {"Helvetica", "Helvetica-Bold", "Helvetica-Oblique", "Helvetica-BoldOblique"};
        for (int i = 0; i < 4; i++) {
            object(out, offsets, 3 + i, "<< /Type /Font /Subtype /Type1 /BaseFont /" + fontNames[i]
                    + " /Encoding /WinAnsiEncoding >>");
        }
        object(out, offsets, 7, "<< /Title (" + escape(title) + ") /Producer (Cabinet de diabetologie) >>");

        for (int i = 0; i < pages.size(); i++) {
            Page page = pages.get(i);
            int contentObject = firstPageObject + i * 2;
            int pageObject = contentObject + 1;
            byte[] raw = page.content.toString().getBytes(StandardCharsets.ISO_8859_1);
            ByteArrayOutputStream compressed = new ByteArrayOutputStream();
            try (OutputStream d = new DeflaterOutputStream(compressed, new Deflater(Deflater.BEST_COMPRESSION))) {
                d.write(raw);
            }
            offsets.add(out.size());
            out.write((contentObject + " 0 obj\n<< /Length " + compressed.size() + " /Filter /FlateDecode >>\nstream\n")
                    .getBytes(StandardCharsets.ISO_8859_1));
            out.write(compressed.toByteArray());
            out.write("\nendstream\nendobj\n".getBytes(StandardCharsets.ISO_8859_1));

            StringBuilder states = new StringBuilder();
            for (Map.Entry<String, String> e : page.alphaStates.entrySet()) {
                states.append("/").append(e.getKey()).append(" << /ca ").append(e.getValue()).append(" /CA ")
                        .append(e.getValue()).append(" >> ");
            }
            object(out, offsets, pageObject, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + num(WIDTH) + " "
                    + num(HEIGHT) + "] /Contents " + contentObject + " 0 R /Resources << /Font << /F1 3 0 R /F2 4 0 R "
                    + "/F3 5 0 R /F4 6 0 R >> /ExtGState << " + states + ">> >> >>");
        }

        int xref = out.size();
        int count = 8 + pages.size() * 2;
        StringBuilder x = new StringBuilder("xref\n0 " + count + "\n0000000000 65535 f \n");
        for (int offset : offsets) {
            x.append(String.format(Locale.ROOT, "%010d 00000 n \n", offset));
        }
        x.append("trailer\n<< /Size ").append(count).append(" /Root 1 0 R /Info 7 0 R >>\nstartxref\n").append(xref)
                .append("\n%%EOF\n");
        out.write(x.toString().getBytes(StandardCharsets.ISO_8859_1));
        return out.toByteArray();
    }

    private static void object(ByteArrayOutputStream out, List<Integer> offsets, int number, String body)
            throws IOException {
        offsets.add(out.size());
        out.write((number + " 0 obj\n" + body + "\nendobj\n").getBytes(StandardCharsets.ISO_8859_1));
    }

    private static String num(float v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    /** Escapes a string for a PDF literal string (Windows-1252, non ASCII as octal). */
    static String escape(String text) {
        StringBuilder sb = new StringBuilder();
        for (byte b : (text == null ? "" : text).getBytes(CP1252)) {
            int c = b & 0xFF;
            if (c == '(' || c == ')' || c == '\\') {
                sb.append('\\').append((char) c);
            } else if (c >= 32 && c < 127) {
                sb.append((char) c);
            } else {
                sb.append(String.format("\\%03o", c));
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ page

    public static final class Page {
        private final StringBuilder content = new StringBuilder();
        private final Map<String, String> alphaStates = new LinkedHashMap<>();

        private static String y(float top) {
            return num(HEIGHT - top);
        }

        private static String color(int rgb, boolean fill) {
            float r = ((rgb >> 16) & 0xFF) / 255f;
            float g = ((rgb >> 8) & 0xFF) / 255f;
            float b = (rgb & 0xFF) / 255f;
            return String.format(Locale.ROOT, "%.3f %.3f %.3f %s\n", r, g, b, fill ? "rg" : "RG");
        }

        // ---- shapes

        public Page rect(float x, float top, float w, float h, int fill) {
            content.append(color(fill, true)).append(num(x)).append(' ').append(y(top + h)).append(' ').append(num(w))
                    .append(' ').append(num(h)).append(" re f\n");
            return this;
        }

        public Page strokeRect(float x, float top, float w, float h, int stroke, float lineWidth) {
            content.append(color(stroke, false)).append(num(lineWidth)).append(" w\n").append(num(x)).append(' ')
                    .append(y(top + h)).append(' ').append(num(w)).append(' ').append(num(h)).append(" re S\n");
            return this;
        }

        /** Rounded rectangle; fill or stroke may be -1; dashed draws a dashed outline. */
        public Page roundRect(float x, float top, float w, float h, float r, int fill, int stroke, float lineWidth,
                              boolean dashed) {
            Path p = path();
            float rr = Math.min(r, Math.min(w, h) / 2);
            float k = 0.5523f * rr;
            p.moveTo(x + rr, top);
            p.lineTo(x + w - rr, top);
            p.curveTo(x + w - rr + k, top, x + w, top + rr - k, x + w, top + rr);
            p.lineTo(x + w, top + h - rr);
            p.curveTo(x + w, top + h - rr + k, x + w - rr + k, top + h, x + w - rr, top + h);
            p.lineTo(x + rr, top + h);
            p.curveTo(x + rr - k, top + h, x, top + h - rr + k, x, top + h - rr);
            p.lineTo(x, top + rr);
            p.curveTo(x, top + rr - k, x + rr - k, top, x + rr, top);
            p.close();
            p.paint(fill, stroke, lineWidth, dashed);
            return this;
        }

        public Page roundRect(float x, float top, float w, float h, float r, int fill) {
            return roundRect(x, top, w, h, r, fill, -1, 0, false);
        }

        public Page line(float x1, float top1, float x2, float top2, int rgb, float lineWidth) {
            content.append(color(rgb, false)).append(num(lineWidth)).append(" w\n").append(num(x1)).append(' ')
                    .append(y(top1)).append(" m ").append(num(x2)).append(' ').append(y(top2)).append(" l S\n");
            return this;
        }

        public Page circle(float cx, float cy, float radius, int fill, int stroke, float lineWidth) {
            Path p = path();
            float k = 0.5523f * radius;
            p.moveTo(cx + radius, cy);
            p.curveTo(cx + radius, cy + k, cx + k, cy + radius, cx, cy + radius);
            p.curveTo(cx - k, cy + radius, cx - radius, cy + k, cx - radius, cy);
            p.curveTo(cx - radius, cy - k, cx - k, cy - radius, cx, cy - radius);
            p.curveTo(cx + k, cy - radius, cx + radius, cy - k, cx + radius, cy);
            p.close();
            p.paint(fill, stroke, lineWidth, false);
            return this;
        }

        public Path path() {
            return new Path(this);
        }

        /** Runs the drawing with a constant transparency (0 = invisible, 1 = opaque). */
        public Page withAlpha(float alpha, Runnable drawing) {
            String value = num(alpha);
            String name = "GS" + value.replace(".", "");
            alphaStates.putIfAbsent(name, value);
            content.append("q /").append(name).append(" gs\n");
            drawing.run();
            content.append("Q\n");
            return this;
        }

        // ---- text

        /** Draws text with its BASELINE at the given y (from the top). */
        public Page text(float x, float baseline, String text, Font font, float size, int rgb) {
            if (text == null || text.isEmpty()) {
                return this;
            }
            content.append("BT\n").append(color(rgb, true)).append('/').append(font.resource).append(' ')
                    .append(num(size)).append(" Tf\n").append(num(x)).append(' ').append(y(baseline)).append(" Td\n(")
                    .append(escape(text)).append(") Tj\nET\n");
            return this;
        }

        public Page textRight(float rightX, float baseline, String text, Font font, float size, int rgb) {
            return text(rightX - textWidth(text, font, size), baseline, text, font, size, rgb);
        }

        public Page textCentered(float centerX, float baseline, String text, Font font, float size, int rgb) {
            return text(centerX - textWidth(text, font, size) / 2, baseline, text, font, size, rgb);
        }

        /** Text rotated counter-clockwise by the angle (degrees) around the point (x, baseline). */
        public Page textRotated(float x, float baseline, String text, Font font, float size, int rgb, float degrees) {
            double a = Math.toRadians(degrees);
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            content.append("BT\n").append(color(rgb, true)).append('/').append(font.resource).append(' ')
                    .append(num(size)).append(" Tf\n").append(num(cos)).append(' ').append(num(sin)).append(' ')
                    .append(num(-sin)).append(' ').append(num(cos)).append(' ').append(num(x)).append(' ')
                    .append(y(baseline)).append(" Tm\n(").append(escape(text)).append(") Tj\nET\n");
            return this;
        }

        /** Draws wrapped text and returns the y of the line after the last one. */
        public float paragraph(float x, float baseline, String text, Font font, float size, int rgb, float maxWidth,
                               float leading) {
            float y = baseline;
            for (String line : wrap(text, font, size, maxWidth)) {
                text(x, y, line, font, size, rgb);
                y += leading;
            }
            return y;
        }
    }

    /** A bezier path (coordinates from the top-left like everything else). */
    public static final class Path {
        private final Page page;
        private final StringBuilder ops = new StringBuilder();

        private Path(Page page) {
            this.page = page;
        }

        public Path moveTo(float x, float top) {
            ops.append(num(x)).append(' ').append(Page.y(top)).append(" m\n");
            return this;
        }

        public Path lineTo(float x, float top) {
            ops.append(num(x)).append(' ').append(Page.y(top)).append(" l\n");
            return this;
        }

        public Path curveTo(float x1, float t1, float x2, float t2, float x3, float t3) {
            ops.append(num(x1)).append(' ').append(Page.y(t1)).append(' ').append(num(x2)).append(' ')
                    .append(Page.y(t2)).append(' ').append(num(x3)).append(' ').append(Page.y(t3)).append(" c\n");
            return this;
        }

        public Path close() {
            ops.append("h\n");
            return this;
        }

        public Page fill(int rgb) {
            return paint(rgb, -1, 0, false);
        }

        public Page stroke(int rgb, float lineWidth) {
            return paint(-1, rgb, lineWidth, false);
        }

        Page paint(int fill, int stroke, float lineWidth, boolean dashed) {
            StringBuilder c = page.content;
            if (fill < 0 && stroke < 0) {
                return page;
            }
            if (fill >= 0) {
                c.append(Page.color(fill, true));
            }
            if (stroke >= 0) {
                c.append(Page.color(stroke, false)).append(num(lineWidth)).append(" w\n");
                c.append(dashed ? "[3 2] 0 d\n" : "[] 0 d\n");
            }
            c.append(ops);
            c.append(fill >= 0 && stroke >= 0 ? "B\n" : fill >= 0 ? "f\n" : "S\n");
            if (dashed) {
                c.append("[] 0 d\n");
            }
            return page;
        }
    }
}
