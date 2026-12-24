package ma.clinic.consultation.pdf;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import ma.clinic.consultation.pdf.PdfData.Cabinet;
import ma.clinic.consultation.pdf.PdfData.Patient;
import ma.clinic.consultation.pdf.SimplePdf.Font;
import ma.clinic.consultation.pdf.SimplePdf.Page;

/**
 * Common look of the three documents: letterhead (logo, cabinet, doctor), title pill, footer with the
 * confidentiality notice and the contact line, DRAFT watermark, page numbers and a faint watermark drawing.
 * It also keeps track of the current page and vertical position so that long content flows on new pages.
 */
final class DocumentFrame {

    static final int NAVY = 0x0F3C8B;
    static final int BLUE = 0x1A6FC4;
    static final int CYAN = 0x1BA0DC;
    static final int PANEL = 0xE8F0FB;
    static final int TEXT = 0x1B2A41;
    static final int MUTED = 0x5B6B85;
    static final int WHITE = 0xFFFFFF;

    static final float LEFT = 36;
    static final float RIGHT = SimplePdf.WIDTH - 36;
    static final float FOOTER_TOP = 770;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    final SimplePdf pdf = new SimplePdf();
    final List<Page> pages = new ArrayList<>();
    final Cabinet cabinet;
    final Patient patient;
    final String title;
    final String footerNote;
    final boolean draft;
    final boolean watermarkDrawing;
    Page page;
    float y;

    DocumentFrame(Cabinet cabinet, Patient patient, String title, String footerNote, boolean draft,
                  boolean watermarkDrawing) {
        this.cabinet = cabinet;
        this.patient = patient;
        this.title = title;
        this.footerNote = footerNote;
        this.draft = draft;
        this.watermarkDrawing = watermarkDrawing;
        pdf.title(title + (patient == null ? "" : " - " + patient.fullName()));
        newPage(true);
    }

    static String date(LocalDate d) {
        return d == null ? "" : d.format(DATE);
    }

    static String text(String s) {
        return s == null ? "" : s.trim();
    }

    static boolean has(String s) {
        return s != null && !s.isBlank();
    }

    // ------------------------------------------------------------------ pages

    /** Starts a page; the first page has the full letterhead and the title, the next ones a compact header. */
    void newPage(boolean first) {
        page = pdf.addPage();
        pages.add(page);
        if (first) {
            y = letterhead(page);
        } else {
            page.text(LEFT, 44, cabinet.name(), Font.BOLD, 10, NAVY);
            page.textRight(RIGHT, 44, title + (patient == null ? "" : "  -  " + patient.fullName()), Font.REGULAR, 9, MUTED);
            page.line(LEFT, 52, RIGHT, 52, CYAN, 1.2f);
            y = 76;
        }
    }

    /** Makes sure there are at least {@code height} points left before the footer, otherwise starts a new page. */
    void ensure(float height) {
        if (y + height > FOOTER_TOP - 8) {
            newPage(false);
        }
    }

    // ------------------------------------------------------------------ letterhead

    private float letterhead(Page p) {
        logo(p, 38, 28, 70);
        p.line(124, 30, 124, 100, NAVY, 1.6f);
        float nameY = 52;
        for (String line : SimplePdf.wrap(cabinet.name().toUpperCase(java.util.Locale.ROOT), Font.BOLD, 19, 190)) {
            p.text(136, nameY, line, Font.BOLD, 19, NAVY);
            nameY += 22;
        }
        if (has(cabinet.tagline())) {
            p.text(136, nameY + 2, cabinet.tagline(), Font.ITALIC, 9.5f, BLUE);
        }
        p.line(338, 26, 338, 108, NAVY, 1.6f);
        p.text(352, 48, cabinet.doctorName(), Font.BOLD, 17, NAVY);
        p.text(352, 66, has(cabinet.specialty()) ? cabinet.specialty() : "Médecin spécialiste en diabétologie",
                Font.ITALIC, 10.5f, BLUE);
        if (has(cabinet.registrationNumber())) {
            p.text(352, 79, "N° d'inscription : " + cabinet.registrationNumber(), Font.REGULAR, 7.5f, MUTED);
        }
        p.line(352, 83, RIGHT, 83, NAVY, 0.6f);
        float cy = 95;
        cy = contactLine(p, 352, cy, 0, cabinet.address(), 8.5f, 205);
        cy = contactLine(p, 352, cy, 1, cabinet.phone(), 8.5f, 205);
        contactLine(p, 352, cy, 2, cabinet.email(), 8.5f, 205);
        if (has(cabinet.arabicLine())) {
            p.textRight(RIGHT, 24, cabinet.arabicLine(), Font.REGULAR, 7, MUTED);
        }
        p.rect(LEFT - 14, 126, SimplePdf.WIDTH - 2 * (LEFT - 14), 2.2f, CYAN);
        return 138;
    }

    /** icon: 0 = location pin, 1 = phone, 2 = envelope. Returns the next line position. */
    private float contactLine(Page p, float x, float baseline, int icon, String value, float size, float maxWidth) {
        if (!has(value)) {
            return baseline;
        }
        icon(p, x + 4, baseline - 3.2f, icon, NAVY);
        float yy = p.paragraph(x + 16, baseline, value, Font.REGULAR, size, TEXT, maxWidth - 16, size + 2);
        return yy + 0.5f;
    }

    static void icon(Page p, float cx, float cy, int icon, int color) {
        switch (icon) {
            case 0 -> {
                p.circle(cx, cy - 1, 3.4f, color, -1, 0);
                p.path().moveTo(cx - 2.9f, cy + 0.6f).lineTo(cx + 2.9f, cy + 0.6f).lineTo(cx, cy + 5.2f).close().fill(color);
                p.circle(cx, cy - 1, 1.1f, WHITE, -1, 0);
            }
            case 1 -> {
                p.roundRect(cx - 2.6f, cy - 4, 5.2f, 8, 1.4f, color);
                p.rect(cx - 1.6f, cy - 2.8f, 3.2f, 4.6f, WHITE);
                p.circle(cx, cy + 2.6f, 0.5f, WHITE, -1, 0);
            }
            default -> {
                p.rect(cx - 4, cy - 2.8f, 8, 5.6f, color);
                p.line(cx - 4, cy - 2.8f, cx, cy + 0.4f, WHITE, 0.8f);
                p.line(cx + 4, cy - 2.8f, cx, cy + 0.4f, WHITE, 0.8f);
            }
        }
    }

    /** The drop with a cross inside a ring: a simple original logo drawn with vector shapes. */
    static void logo(Page p, float x, float top, float size) {
        float cx = x + size / 2;
        float cy = top + size / 2;
        p.circle(cx, cy, size / 2, NAVY, -1, 0);
        p.circle(cx, cy, size / 2 - 5, WHITE, -1, 0);
        p.path().moveTo(cx - size * 0.34f, cy + size * 0.18f)
                .curveTo(cx - size * 0.2f, cy + size * 0.46f, cx + size * 0.2f, cy + size * 0.46f, cx + size * 0.34f, cy + size * 0.18f)
                .curveTo(cx + size * 0.2f, cy + size * 0.30f, cx - size * 0.2f, cy + size * 0.30f, cx - size * 0.34f, cy + size * 0.18f)
                .close().fill(CYAN);
        drop(p, cx, cy - size * 0.04f, size * 0.36f, size * 0.50f, CYAN);
        float s = size * 0.07f;
        float px = cx + size * 0.06f;
        float py = cy + size * 0.10f;
        p.rect(px - s / 2, py - s * 1.6f, s, s * 3.2f, WHITE);
        p.rect(px - s * 1.6f, py - s / 2, s * 3.2f, s, WHITE);
    }

    static void drop(Page p, float cx, float cy, float w, float h, int color) {
        p.path().moveTo(cx, cy - h / 2)
                .curveTo(cx + 0.12f * w, cy - 0.28f * h, cx + 0.5f * w, cy - 0.02f * h, cx + 0.5f * w, cy + 0.2f * h)
                .curveTo(cx + 0.5f * w, cy + 0.42f * h, cx + 0.28f * w, cy + 0.5f * h, cx, cy + 0.5f * h)
                .curveTo(cx - 0.28f * w, cy + 0.5f * h, cx - 0.5f * w, cy + 0.42f * h, cx - 0.5f * w, cy + 0.2f * h)
                .curveTo(cx - 0.5f * w, cy - 0.02f * h, cx - 0.12f * w, cy - 0.28f * h, cx, cy - h / 2)
                .close().fill(color);
    }

    /** Draws the navy title pill at the current position and moves down. */
    void drawTitle(String text) {
        float size = 22;
        while (size > 14 && SimplePdf.textWidth(text, Font.BOLD, size) + 60 > RIGHT - LEFT) {
            size -= 1;
        }
        float w = Math.min(SimplePdf.textWidth(text, Font.BOLD, size) + 70, RIGHT - LEFT);
        float x = (SimplePdf.WIDTH - w) / 2;
        page.roundRect(x, y, w, 40, 20, NAVY);
        page.textCentered(SimplePdf.WIDTH / 2, y + 20 + size * 0.35f, text, Font.BOLD, size, WHITE);
        y += 52;
    }

    // ------------------------------------------------------------------ building blocks

    /** Light panel with a bold heading; returns the top of the content area inside it. */
    void panel(float x, float top, float w, float h, String heading) {
        page.roundRect(x, top, w, h, 10, PANEL);
        page.text(x + 14, top + 22, heading, Font.BOLD, 13, NAVY);
    }

    /** "Label : value" on one line, label in bold. Returns the next baseline. */
    float labelled(Page p, float x, float baseline, String label, String value, float size, float maxWidth) {
        String l = label + " : ";
        p.text(x, baseline, l, Font.BOLD, size, TEXT);
        float lw = SimplePdf.textWidth(l, Font.BOLD, size);
        return p.paragraph(x + lw, baseline, value, Font.REGULAR, size, TEXT, maxWidth - lw, size + 3);
    }

    // ------------------------------------------------------------------ finishing

    /** Draws footers, page numbers, watermarks; returns the PDF bytes. */
    byte[] finish() {
        int n = pages.size();
        for (int i = 0; i < n; i++) {
            Page p = pages.get(i);
            footer(p, i + 1, n);
            if (watermarkDrawing && i == 0) {
                p.withAlpha(0.10f, () -> watermark(p));
            }
            if (draft) {
                p.withAlpha(0.13f, () -> p.textRotated(110, 640, "BROUILLON", Font.BOLD, 96, 0xB00020, 45));
                p.roundRect(RIGHT - 150, 8, 150, 16, 4, 0xB00020);
                p.textCentered(RIGHT - 75, 19.5f, "BROUILLON - NON VALIDÉ", Font.BOLD, 8, WHITE);
            }
        }
        return pdf.toBytes();
    }

    private void footer(Page p, int number, int total) {
        // decorative waves in the bottom-left corner
        p.path().moveTo(0, 800).curveTo(60, 800, 110, 828, 170, SimplePdf.HEIGHT).lineTo(0, SimplePdf.HEIGHT).close().fill(0x8FD0F0);
        p.path().moveTo(0, 812).curveTo(40, 814, 80, 832, 112, SimplePdf.HEIGHT).lineTo(0, SimplePdf.HEIGHT).close().fill(NAVY);
        p.rect(LEFT - 14, 780, SimplePdf.WIDTH - 2 * (LEFT - 14), 1.6f, CYAN);
        p.textCentered(SimplePdf.WIDTH / 2 + 30, 796, footerNote, Font.ITALIC, 9, NAVY);
        float x = 150;
        float base = 817;
        if (has(cabinet.address())) {
            icon(p, x, base - 3, 0, NAVY);
            p.text(x + 10, base, cabinet.address(), Font.REGULAR, 7.5f, TEXT);
            x += 18 + SimplePdf.textWidth(cabinet.address(), Font.REGULAR, 7.5f);
        }
        if (has(cabinet.phone())) {
            icon(p, x, base - 3, 1, NAVY);
            p.text(x + 10, base, cabinet.phone(), Font.REGULAR, 7.5f, TEXT);
            x += 18 + SimplePdf.textWidth(cabinet.phone(), Font.REGULAR, 7.5f);
        }
        if (has(cabinet.email())) {
            icon(p, x, base - 3, 2, NAVY);
            p.text(x + 10, base, cabinet.email(), Font.REGULAR, 7.5f, TEXT);
        }
        if (total > 1) {
            p.textRight(RIGHT, 836, "Page " + number + " / " + total, Font.REGULAR, 7.5f, MUTED);
        }
    }

    /** Very light decorative drawing (drop and glucose meter outline, without any value). */
    private static void watermark(Page p) {
        drop(p, 440, 380, 150, 210, CYAN);
        p.roundRect(400, 395, 130, 180, 18, -1, CYAN, 7, false);
        p.roundRect(420, 420, 90, 60, 8, -1, CYAN, 5, false);
        p.circle(465, 540, 10, CYAN, -1, 0);
    }
}
