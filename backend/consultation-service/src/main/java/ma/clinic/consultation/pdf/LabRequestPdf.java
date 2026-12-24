package ma.clinic.consultation.pdf;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import ma.clinic.consultation.pdf.PdfData.CatalogueTest;
import ma.clinic.consultation.pdf.PdfData.Checkbox;
import ma.clinic.consultation.pdf.PdfData.LabRequestDoc;
import ma.clinic.consultation.pdf.PdfData.RenderedLabRequest;
import ma.clinic.consultation.pdf.SimplePdf.Font;

import static ma.clinic.consultation.pdf.DocumentFrame.BLUE;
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

/**
 * DEMANDE D'ANALYSES MÉDICALES: the whole catalogue is printed as a two-column checklist and ONLY the tests that the
 * doctor selected are checked. Nothing is inferred from a diagnosis; the list of drawn checkboxes is returned so that
 * the caller (and the tests) can prove exactly what was checked.
 */
public final class LabRequestPdf {

    private static final float ITEM_PITCH = 12.5f;
    private static final float CATEGORY_HEIGHT = 27;
    private static final float COLUMN_GAP = 22;

    private LabRequestPdf() {
    }

    public static RenderedLabRequest render(LabRequestDoc doc) {
        DocumentFrame f = new DocumentFrame(doc.cabinet(), doc.patient(), "DEMANDE D'ANALYSES MÉDICALES",
                "Document médical confidentiel - À présenter au laboratoire", doc.draft(), false);
        f.drawTitle("DEMANDE D'ANALYSES MÉDICALES");
        infoPanels(f, doc);

        Map<String, List<CatalogueTest>> categories = groupByCategory(doc);
        List<Checkbox> boxes = new ArrayList<>();

        f.page.text(LEFT, f.y + 10, "Analyses demandées", Font.BOLD, 13, NAVY);
        f.page.text(LEFT + SimplePdf.textWidth("Analyses demandées", Font.BOLD, 13) + 8, f.y + 10, "(seules les analyses cochées sont demandées)", Font.ITALIC, 9, MUTED);
        f.y += 22;

        List<List<String>> columns = splitInTwoColumns(categories);
        float needed = columnHeight(columns.get(0), categories);
        needed = Math.max(needed, columnHeight(columns.get(1), categories));
        f.ensure(needed);
        float top = f.y;
        float colWidth = (RIGHT - LEFT - COLUMN_GAP) / 2;
        float endLeft = drawColumn(f, LEFT, top, colWidth, columns.get(0), categories, doc, boxes);
        float endRight = drawColumn(f, LEFT + colWidth + COLUMN_GAP, top, colWidth, columns.get(1), categories, doc, boxes);
        f.page.line(LEFT + colWidth + COLUMN_GAP / 2, top, LEFT + colWidth + COLUMN_GAP / 2, Math.max(endLeft, endRight) - 6,
                0xB9CCE8, 0.8f);
        f.y = Math.max(endLeft, endRight) + 2;

        notes(f, doc);
        signature(f);
        return new RenderedLabRequest(f.finish(), boxes, f.pages.size());
    }

    // ------------------------------------------------------------------ layout

    private static void infoPanels(DocumentFrame f, LabRequestDoc doc) {
        float top = f.y;
        float h = 82;
        f.page.roundRect(LEFT, top, 300, h, 10, PANEL);
        PrescriptionPdf.person(f, LEFT + 14, top + 20);
        f.page.text(LEFT + 36, top + 24, "Informations du patient", Font.BOLD, 13, NAVY);
        var p = doc.patient();
        float by = top + 44;
        f.page.text(LEFT + 14, by, "Nom et Prénom", Font.REGULAR, 10, TEXT);
        f.page.text(LEFT + 100, by, ":  " + p.fullName(), Font.REGULAR, 10.5f, TEXT);
        f.page.text(LEFT + 14, by + 14, "N° Patient", Font.REGULAR, 10, TEXT);
        f.page.text(LEFT + 100, by + 14, ":  " + text(p.code()), Font.REGULAR, 10.5f, TEXT);
        f.page.text(LEFT + 14, by + 28, "Date de naissance", Font.REGULAR, 10, TEXT);
        f.page.text(LEFT + 100, by + 28, ":  " + PrescriptionPdf.dobWithAge(p.dateOfBirth(), doc.date()), Font.REGULAR, 10.5f, TEXT);

        float x2 = LEFT + 316;
        f.page.line(x2 - 8, top + 4, x2 - 8, top + h - 4, NAVY, 1.2f);
        f.page.roundRect(x2, top, RIGHT - x2, h, 10, PANEL);
        PrescriptionPdf.calendar(f, x2 + 14, top + 12);
        f.page.text(x2 + 40, top + 24, "Informations de la demande", Font.BOLD, 12, NAVY);
        f.page.text(x2 + 14, by, "Date :", Font.REGULAR, 10, TEXT);
        f.page.text(x2 + 84, by, date(doc.date()), Font.REGULAR, 10.5f, TEXT);
        f.page.text(x2 + 14, by + 14, "N° Demande :", Font.REGULAR, 10, TEXT);
        f.page.text(x2 + 84, by + 14, text(doc.number()), Font.REGULAR, 10.5f, TEXT);
        if (has(doc.priority())) {
            f.page.text(x2 + 14, by + 28, "Priorité :", Font.REGULAR, 10, TEXT);
            f.page.text(x2 + 84, by + 28, doc.priority(), Font.BOLD, 10.5f, NAVY);
        }
        f.y = top + h + 16;
    }

    /** Categories in catalogue order; selected codes unknown to the catalogue are added so that they stay checked. */
    private static Map<String, List<CatalogueTest>> groupByCategory(LabRequestDoc doc) {
        Map<String, List<CatalogueTest>> map = new LinkedHashMap<>();
        java.util.Set<String> known = new java.util.HashSet<>();
        for (CatalogueTest t : doc.catalogue()) {
            map.computeIfAbsent(text(t.category()).isEmpty() ? "Autres analyses" : t.category(), k -> new ArrayList<>()).add(t);
            known.add(t.code());
        }
        for (String code : doc.selectedCodes()) {
            if (!known.contains(code)) {
                map.computeIfAbsent("Autres analyses", k -> new ArrayList<>()).add(new CatalogueTest(code, code, "Autres analyses"));
            }
        }
        return map;
    }

    private static float columnHeight(List<String> names, Map<String, List<CatalogueTest>> categories) {
        float h = 0;
        for (String n : names) {
            h += CATEGORY_HEIGHT + categories.get(n).size() * ITEM_PITCH + 3;
        }
        return h;
    }

    /** Keeps each category in one piece and picks the split that makes the two columns as even as possible. */
    private static List<List<String>> splitInTwoColumns(Map<String, List<CatalogueTest>> categories) {
        List<String> names = new ArrayList<>(categories.keySet());
        int best = names.size();
        float bestMax = Float.MAX_VALUE;
        for (int k = 0; k <= names.size(); k++) {
            float left = columnHeight(names.subList(0, k), categories);
            float right = columnHeight(names.subList(k, names.size()), categories);
            float max = Math.max(left, right);
            if (max < bestMax) {
                bestMax = max;
                best = k;
            }
        }
        List<List<String>> result = new ArrayList<>();
        result.add(new ArrayList<>(names.subList(0, best)));
        result.add(new ArrayList<>(names.subList(best, names.size())));
        return result;
    }

    private static float drawColumn(DocumentFrame f, float x, float top, float width, List<String> names,
                                    Map<String, List<CatalogueTest>> categories, LabRequestDoc doc, List<Checkbox> boxes) {
        float y = top;
        for (String name : names) {
            f.page.roundRect(x, y, width, 19, 6, PANEL);
            f.page.text(x + 10, y + 13, name.toUpperCase(java.util.Locale.ROOT), Font.BOLD, 9.5f, NAVY);
            y += CATEGORY_HEIGHT;
            for (CatalogueTest t : categories.get(name)) {
                boolean checked = doc.selectedCodes().contains(t.code());
                checkbox(f, x + 8, y - 8.5f, checked);
                f.page.text(x + 24, y, t.label(), checked ? Font.BOLD : Font.REGULAR, 9.5f, checked ? NAVY : TEXT);
                boxes.add(new Checkbox(t.code(), t.label(), checked));
                y += ITEM_PITCH;
            }
            y += 3;
        }
        return y;
    }

    /** A real checkbox drawn with vector shapes: filled with a white tick when checked, an empty square otherwise. */
    private static void checkbox(DocumentFrame f, float x, float top, boolean checked) {
        float s = 9;
        if (checked) {
            f.page.rect(x, top, s, s, NAVY);
            f.page.line(x + 1.8f, top + 4.8f, x + 3.9f, top + 7.2f, WHITE, 1.5f);
            f.page.line(x + 3.9f, top + 7.2f, x + 7.5f, top + 1.6f, WHITE, 1.5f);
        } else {
            f.page.rect(x, top, s, s, WHITE);
            f.page.strokeRect(x, top, s, s, NAVY, 0.9f);
        }
    }

    /** Clinical indication and extra instructions (only when the doctor wrote something), in one compact panel. */
    private static void notes(DocumentFrame f, LabRequestDoc doc) {
        boolean ind = has(doc.clinicalIndication());
        boolean ins = has(doc.additionalInstructions());
        if (!ind && !ins) {
            return;
        }
        float width = RIGHT - LEFT - 28;
        int lines = 0;
        if (ind) {
            lines += SimplePdf.wrap("Indication clinique : " + doc.clinicalIndication(), Font.REGULAR, 10, width).size();
        }
        if (ins) {
            lines += SimplePdf.wrap("Instructions : " + doc.additionalInstructions(), Font.REGULAR, 10, width).size();
        }
        float h = 18 + lines * 13;
        f.ensure(h + 8);
        f.page.roundRect(LEFT, f.y, RIGHT - LEFT, h, 10, PANEL);
        float y = f.y + 18;
        if (ind) {
            y = f.labelled(f.page, LEFT + 14, y, "Indication clinique", doc.clinicalIndication(), 10, width) ;
        }
        if (ins) {
            f.labelled(f.page, LEFT + 14, y, "Instructions", doc.additionalInstructions(), 10, width);
        }
        f.y += h + 4;
    }

    private static void signature(DocumentFrame f) {
        if (f.y > 686) {
            f.newPage(false);
        }
        float top = Math.min(Math.max(f.y, 676), 686);
        f.page.textCentered(430, top + 14, "Signature et Cachet", Font.BOLD, 12, NAVY);
        f.page.roundRect(335, top + 22, 190, 56, 10, -1, BLUE, 0.9f, true);
        f.page.textCentered(430, top + 54, "Cachet du Médecin", Font.ITALIC, 11, 0x6C8FC0);
        f.page.text(LEFT + 6, top + 20, "Prescripteur", Font.BOLD, 11, NAVY);
        f.page.text(LEFT + 6, top + 36, f.cabinet.doctorName(), Font.REGULAR, 10.5f, TEXT);
        f.y = top + 82;
    }
}
