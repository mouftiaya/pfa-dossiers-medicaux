package ma.clinic.consultation.pdf;

import java.time.LocalDate;
import java.time.Period;

import ma.clinic.consultation.pdf.PdfData.MedicationItem;
import ma.clinic.consultation.pdf.PdfData.PrescriptionDoc;
import ma.clinic.consultation.pdf.PdfData.Rendered;
import ma.clinic.consultation.pdf.SimplePdf.Font;

import static ma.clinic.consultation.pdf.DocumentFrame.BLUE;
import static ma.clinic.consultation.pdf.DocumentFrame.CYAN;
import static ma.clinic.consultation.pdf.DocumentFrame.LEFT;
import static ma.clinic.consultation.pdf.DocumentFrame.MUTED;
import static ma.clinic.consultation.pdf.DocumentFrame.NAVY;
import static ma.clinic.consultation.pdf.DocumentFrame.PANEL;
import static ma.clinic.consultation.pdf.DocumentFrame.RIGHT;
import static ma.clinic.consultation.pdf.DocumentFrame.TEXT;
import static ma.clinic.consultation.pdf.DocumentFrame.WHITE;
import static ma.clinic.consultation.pdf.DocumentFrame.date;
import static ma.clinic.consultation.pdf.DocumentFrame.has;
import static ma.clinic.consultation.pdf.DocumentFrame.text;

/** ORDONNANCE MÉDICALE: only the medication lines typed by the doctor, nothing added by the system. */
public final class PrescriptionPdf {

    private static final float ITEM_WIDTH = 370;

    private PrescriptionPdf() {
    }

    public static Rendered render(PrescriptionDoc doc) {
        DocumentFrame f = new DocumentFrame(doc.cabinet(), doc.patient(), "ORDONNANCE MÉDICALE",
                "Document médical confidentiel - À remettre au patient", doc.draft(), true);
        f.drawTitle("ORDONNANCE MÉDICALE");
        infoPanels(f, doc);

        f.page.roundRect(LEFT, f.y, 270, 34, 12, NAVY);
        pill(f, LEFT + 18, f.y + 17);
        f.page.text(LEFT + 44, f.y + 22, "Médicaments prescrits", Font.BOLD, 14, WHITE);
        f.y += 46;

        int n = 1;
        for (MedicationItem item : doc.items()) {
            float h = itemHeight(item);
            f.ensure(h + 8);
            drawItem(f, n++, item, h);
        }
        if (doc.items().isEmpty()) {
            f.page.text(LEFT + 6, f.y + 12, "Aucun médicament.", Font.ITALIC, 11, MUTED);
            f.y += 30;
        }

        float needed = (has(doc.additionalInstructions()) ? instructionsHeight(doc.additionalInstructions()) + 10 : 0) + 86;
        if (f.y + needed > DocumentFrame.FOOTER_TOP - 4) {
            f.newPage(false);
        }
        if (has(doc.additionalInstructions())) {
            instructions(f, doc.additionalInstructions());
        }
        bottomRow(f, doc);
        return new Rendered(f.finish(), f.pages.size());
    }

    private static void infoPanels(DocumentFrame f, PrescriptionDoc doc) {
        float top = f.y;
        float h = 82;
        f.page.roundRect(LEFT, top, 300, h, 10, PANEL);
        person(f, LEFT + 14, top + 20);
        f.page.text(LEFT + 36, top + 24, "Informations du patient", Font.BOLD, 13, NAVY);
        var p = doc.patient();
        float by = top + 44;
        f.page.text(LEFT + 14, by, "Nom et Prénom", Font.REGULAR, 10, TEXT);
        f.page.text(LEFT + 100, by, ":  " + p.fullName(), Font.REGULAR, 10.5f, TEXT);
        f.page.text(LEFT + 14, by + 14, "N° Patient", Font.REGULAR, 10, TEXT);
        f.page.text(LEFT + 100, by + 14, ":  " + text(p.code()), Font.REGULAR, 10.5f, TEXT);
        f.page.text(LEFT + 14, by + 28, "Date de naissance", Font.REGULAR, 10, TEXT);
        f.page.text(LEFT + 100, by + 28, ":  " + dobWithAge(p.dateOfBirth(), doc.date()), Font.REGULAR, 10.5f, TEXT);

        float x2 = LEFT + 316;
        f.page.line(x2 - 8, top + 4, x2 - 8, top + h - 4, NAVY, 1.2f);
        f.page.roundRect(x2, top, RIGHT - x2, h, 10, PANEL);
        calendar(f, x2 + 14, top + 12);
        f.page.text(x2 + 40, top + 24, "Informations de prescription", Font.BOLD, 12, NAVY);
        f.page.text(x2 + 14, by, "Date :", Font.REGULAR, 10, TEXT);
        f.page.text(x2 + 52, by, date(doc.date()), Font.REGULAR, 10.5f, TEXT);
        f.page.text(x2 + 14, by + 14, "N° Ordonnance :", Font.REGULAR, 10, TEXT);
        f.page.text(x2 + 94, by + 14, text(doc.number()), Font.REGULAR, 10.5f, TEXT);
        f.y = top + h + 12;
    }

    static String dobWithAge(LocalDate dob, LocalDate at) {
        if (dob == null) {
            return "";
        }
        LocalDate ref = at == null ? LocalDate.now() : at;
        int age = Period.between(dob, ref).getYears();
        return date(dob) + " (Âge : " + age + " ans)";
    }

    // ------------------------------------------------------------------ medication lines

    private static java.util.List<String[]> lines(MedicationItem m) {
        java.util.List<String[]> rows = new java.util.ArrayList<>();
        if (has(m.form())) {
            rows.add(new String[] {"Forme", m.form()});
        }
        if (has(m.route())) {
            rows.add(new String[] {"Voie", m.route()});
        }
        String dosage = (has(m.frequency()) ? m.frequency().trim() : "")
                + (has(m.frequency()) && has(m.instructions()) ? " - " : "")
                + (has(m.instructions()) ? m.instructions().trim() : "");
        if (has(dosage)) {
            rows.add(new String[] {"Posologie", dosage});
        }
        return rows;
    }

    private static String title(MedicationItem m) {
        return (text(m.name()) + " " + text(m.dosage())).trim();
    }

    private static float itemHeight(MedicationItem m) {
        float h = 24;
        for (String[] row : lines(m)) {
            float lw = SimplePdf.textWidth(row[0] + " : ", Font.BOLD, 11);
            h += SimplePdf.wrap(row[1], Font.REGULAR, 11, ITEM_WIDTH - 40 - lw).size() * 14;
        }
        if (has(m.duration()) || has(m.quantity())) {
            h += 14;
        }
        if (has(m.notes())) {
            h += SimplePdf.wrap(m.notes(), Font.ITALIC, 10, ITEM_WIDTH - 40).size() * 13;
        }
        return h + 6;
    }

    private static void drawItem(DocumentFrame f, int number, MedicationItem m, float height) {
        var p = f.page;
        float top = f.y;
        p.circle(LEFT + 14, top + 12, 12, BLUE, -1, 0);
        p.textCentered(LEFT + 14, top + 17, String.valueOf(number), Font.BOLD, 13, WHITE);
        float x = LEFT + 40;
        float y = top + 18;
        y = p.paragraph(x, y, title(m), Font.BOLD, 14, NAVY, ITEM_WIDTH - 40, 16);
        y += -2;
        for (String[] row : lines(m)) {
            float lw = SimplePdf.textWidth(row[0] + " : ", Font.BOLD, 11);
            p.text(x, y + 4, row[0] + " : ", Font.BOLD, 11, TEXT);
            y = p.paragraph(x + lw, y + 4, row[1], Font.REGULAR, 11, TEXT, ITEM_WIDTH - 40 - lw, 14) - 4;
            y += 0;
        }
        if (has(m.duration()) || has(m.quantity())) {
            float cx = x;
            float base = y + 4;
            if (has(m.duration())) {
                p.text(cx, base, "Durée : ", Font.BOLD, 11, TEXT);
                cx += SimplePdf.textWidth("Durée : ", Font.BOLD, 11);
                p.text(cx, base, m.duration(), Font.REGULAR, 11, TEXT);
                cx += SimplePdf.textWidth(m.duration(), Font.REGULAR, 11) + 10;
            }
            if (has(m.duration()) && has(m.quantity())) {
                p.text(cx, base, "|", Font.REGULAR, 11, MUTED);
                cx += 14;
            }
            if (has(m.quantity())) {
                p.text(cx, base, "Quantité : ", Font.BOLD, 11, TEXT);
                cx += SimplePdf.textWidth("Quantité : ", Font.BOLD, 11);
                p.text(cx, base, m.quantity(), Font.REGULAR, 11, TEXT);
            }
            y = base + 10;
        }
        if (has(m.notes())) {
            y = p.paragraph(x, y + 4, m.notes(), Font.ITALIC, 10, MUTED, ITEM_WIDTH - 40, 13);
        }
        float bottom = top + height;
        p.line(LEFT, bottom - 4, LEFT + ITEM_WIDTH, bottom - 4, 0xB9CCE8, 0.8f);
        f.y = bottom + 6;
    }

    // ------------------------------------------------------------------ bottom of the page

    private static java.util.List<String> instructionLines(String s) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String raw : s.replace("\r", "").split("\n")) {
            if (!raw.isBlank()) {
                out.addAll(SimplePdf.wrap(raw.trim(), Font.REGULAR, 10.5f, RIGHT - LEFT - 76));
            }
        }
        return out;
    }

    private static float instructionsHeight(String s) {
        return 36 + instructionLines(s).size() * 13;
    }

    private static void instructions(DocumentFrame f, String s) {
        float h = instructionsHeight(s);
        f.page.roundRect(LEFT, f.y, RIGHT - LEFT, h, 10, PANEL);
        f.page.circle(LEFT + 24, f.y + 22, 10, NAVY, -1, 0);
        f.page.textCentered(LEFT + 24, f.y + 27, "i", Font.BOLD, 13, WHITE);
        f.page.text(LEFT + 44, f.y + 26, "Instructions complémentaires", Font.BOLD, 13, NAVY);
        float y = f.y + 44;
        for (String line : instructionLines(s)) {
            f.page.line(LEFT + 46, y - 3, LEFT + 49, y, NAVY, 1.3f);
            f.page.line(LEFT + 49, y, LEFT + 55, y - 8, NAVY, 1.3f);
            f.page.text(LEFT + 62, y, line, Font.REGULAR, 10.5f, TEXT);
            y += 13;
        }
        f.y += h + 10;
    }

    private static void bottomRow(DocumentFrame f, PrescriptionDoc doc) {
        float top = Math.max(f.y, 676);
        if (top + 86 > DocumentFrame.FOOTER_TOP) {
            top = DocumentFrame.FOOTER_TOP - 86;
        }
        calendar(f, LEFT + 6, top + 6);
        f.page.text(LEFT + 44, top + 20, "Prochain rendez-vous", Font.BOLD, 13, NAVY);
        f.page.text(LEFT + 44, top + 40, doc.nextAppointment() == null ? "À définir avec le cabinet"
                : "Date : " + date(doc.nextAppointment()), Font.REGULAR, 11, TEXT);
        f.page.line(300, top + 2, 300, top + 80, NAVY, 1.2f);
        f.page.textCentered(430, top + 14, "Signature et Cachet", Font.BOLD, 12, NAVY);
        f.page.roundRect(335, top + 22, 190, 56, 10, -1, BLUE, 0.9f, true);
        f.page.textCentered(430, top + 54, "Cachet du Médecin", Font.ITALIC, 11, 0x6C8FC0);
        f.y = top + 86;
    }

    // ------------------------------------------------------------------ small icons

    static void person(DocumentFrame f, float cx, float cy) {
        f.page.circle(cx, cy - 3, 5, NAVY, -1, 0);
        f.page.path().moveTo(cx - 9, cy + 11).curveTo(cx - 9, cy + 2, cx + 9, cy + 2, cx + 9, cy + 11).close().fill(NAVY);
    }

    static void calendar(DocumentFrame f, float x, float top) {
        f.page.roundRect(x, top + 2, 20, 18, 3, WHITE, NAVY, 1.4f, false);
        f.page.rect(x, top + 2, 20, 5, NAVY);
        for (int r = 0; r < 2; r++) {
            for (int c = 0; c < 3; c++) {
                f.page.rect(x + 3 + c * 5.5f, top + 10 + r * 4.5f, 3.2f, 2.6f, BLUE);
            }
        }
    }

    private static void pill(DocumentFrame f, float cx, float cy) {
        f.page.roundRect(cx - 9, cy - 4.5f, 18, 9, 4.5f, -1, WHITE, 1.4f, false);
        f.page.line(cx, cy - 4.5f, cx, cy + 4.5f, WHITE, 1.2f);
    }

    static int unusedCyanForImports() {
        return CYAN;
    }
}
