package ma.clinic.consultation.pdf;

import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import ma.clinic.consultation.pdf.PdfData.LabValue;
import ma.clinic.consultation.pdf.PdfData.Rendered;
import ma.clinic.consultation.pdf.PdfData.ReportDoc;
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
 * COMPTE RENDU DE CONSULTATION MÉDICALE: summary of the visit written by the doctor, in eight sections. It only shows
 * what was entered (or the validated laboratory results already in the record) and only mentions that an ordonnance
 * or a laboratory request exists, without repeating their content.
 */
public final class ConsultationReportPdf {

    private static final int BORDER = 0xC9D8EE;
    private static final float LABEL_WIDTH = 150;

    private ConsultationReportPdf() {
    }

    public static Rendered render(ReportDoc d) {
        DocumentFrame f = new DocumentFrame(d.cabinet(), d.patient(), "COMPTE RENDU DE CONSULTATION",
                "Document médical confidentiel - Secret médical", d.draft(), true);
        f.drawTitle("COMPTE RENDU DE CONSULTATION MÉDICALE");

        section(f, "1. IDENTIFICATION DU PATIENT", 70);
        var p = d.patient();
        List<String[]> id = new ArrayList<>();
        id.add(new String[] {"Nom et prénom", p.fullName()});
        id.add(new String[] {"N° patient", text(p.code())});
        id.add(new String[] {"Date de naissance", date(p.dateOfBirth())});
        id.add(new String[] {"Âge", p.dateOfBirth() == null ? "" : PrescriptionPdf.dobWithAge(p.dateOfBirth(), d.date())
                .replaceAll("^.*\\(Âge : ", "").replace(")", "")});
        id.add(new String[] {"Sexe", genderLabel(p.gender())});
        id.add(new String[] {"Date de consultation", date(d.date()) + (d.time() == null ? ""
                : " à " + d.time().format(DateTimeFormatter.ofPattern("HH:mm")))});
        id.add(new String[] {"N° de consultation", text(d.consultationNumber())});
        table(f, id);

        section(f, "2. MOTIF DE CONSULTATION", 50);
        List<String[]> motif = new ArrayList<>();
        add(motif, "Motif", d.reason());
        add(motif, "Plainte principale", d.mainComplaint());
        tableOrEmpty(f, motif);

        section(f, "3. ANTÉCÉDENTS MÉDICAUX", 70);
        List<String[]> hist = new ArrayList<>();
        add(hist, "Type de diabète", d.diabetesType());
        add(hist, "Durée du diabète", d.diabetesDuration());
        add(hist, "Antécédents personnels", d.personalHistory());
        add(hist, "Antécédents familiaux", d.familyHistory());
        add(hist, "Allergies", d.allergies());
        add(hist, "Traitement en cours", d.currentTreatment());
        tableOrEmpty(f, hist);

        section(f, "4. EXAMEN CLINIQUE", 70);
        List<String[]> exam = new ArrayList<>();
        if (d.weightKg() != null) {
            exam.add(new String[] {"Poids", number(d.weightKg(), 1) + " kg"});
        }
        if (d.heightCm() != null) {
            exam.add(new String[] {"Taille", number(d.heightCm(), 0) + " cm"});
        }
        if (d.bmi() != null) {
            exam.add(new String[] {"IMC", number(d.bmi(), 1) + " kg/m2"});
        }
        if (has(d.bloodPressure())) {
            String bp = d.bloodPressure().trim();
            exam.add(new String[] {"Tension artérielle", bp.matches("\\d+\\s*/\\s*\\d+") ? bp + " mmHg" : bp});
        }
        if (d.heartRate() != null) {
            exam.add(new String[] {"Fréquence cardiaque", d.heartRate() + " bpm"});
        }
        if (d.capillaryGlucoseMgDl() != null) {
            exam.add(new String[] {"Glycémie capillaire", number(d.capillaryGlucoseMgDl(), 0) + " mg/dL"});
        }
        add(exam, "Observations cliniques", d.clinicalObservations());
        tableOrEmpty(f, exam);

        section(f, "5. BILAN BIOLOGIQUE", 60);
        labTable(f, d.labValues());

        section(f, "6. ÉVALUATION MÉDICALE", 60);
        List<String[]> eval = new ArrayList<>();
        add(eval, "Équilibre glycémique", d.glycemicAssessment());
        add(eval, "Évaluation du médecin", d.assessment());
        add(eval, "Diagnostic / conclusion", d.diagnosis());
        tableOrEmpty(f, eval);

        section(f, "7. CONDUITE À TENIR", 60);
        List<String[]> plan = new ArrayList<>();
        add(plan, "Recommandations", d.recommendations());
        add(plan, "Traitement", d.treatmentInfo());
        add(plan, "Suivi", d.followUp());
        if (has(d.prescriptionNumber())) {
            plan.add(new String[] {"Ordonnance", "Ordonnance n° " + d.prescriptionNumber() + " établie (document séparé)"});
        }
        if (has(d.labRequestNumber())) {
            plan.add(new String[] {"Demande d'analyses", "Demande n° " + d.labRequestNumber() + " établie (document séparé)"});
        }
        tableOrEmpty(f, plan);

        section(f, "8. PROCHAIN RENDEZ-VOUS", 50);
        List<String[]> next = new ArrayList<>();
        if (d.nextAppointment() != null) {
            next.add(new String[] {"Date", date(d.nextAppointment())});
        }
        add(next, "Observations", d.additionalNotes());
        tableOrEmpty(f, next);

        signature(f, d);
        return new Rendered(f.finish(), f.pages.size());
    }

    // ------------------------------------------------------------------ helpers

    private static void add(List<String[]> rows, String label, String value) {
        if (has(value)) {
            rows.add(new String[] {label, value.trim()});
        }
    }

    private static String number(double v, int decimals) {
        return String.format(Locale.FRANCE, "%." + decimals + "f", v);
    }

    private static String genderLabel(String g) {
        if (g == null) {
            return "";
        }
        return switch (g.trim().toUpperCase(Locale.ROOT)) {
            case "F", "FEMME", "FEMALE" -> "Féminin";
            case "M", "HOMME", "MALE" -> "Masculin";
            default -> g;
        };
    }

    private static void section(DocumentFrame f, String title, float minSpace) {
        f.ensure(minSpace);
        f.y += 6;
        f.page.roundRect(LEFT, f.y, RIGHT - LEFT, 21, 7, NAVY);
        f.page.text(LEFT + 12, f.y + 14.5f, title, Font.BOLD, 10.5f, WHITE);
        f.y += 27;
    }

    private static void tableOrEmpty(DocumentFrame f, List<String[]> rows) {
        if (rows.isEmpty()) {
            f.page.text(LEFT + 4, f.y + 10, "Non renseigné.", Font.ITALIC, 9.5f, MUTED);
            f.y += 18;
        } else {
            table(f, rows);
        }
    }

    /** Label / value rows with a tinted label column; a long value wraps and a row never splits across pages. */
    private static void table(DocumentFrame f, List<String[]> rows) {
        float valueWidth = RIGHT - LEFT - LABEL_WIDTH - 16;
        for (String[] row : rows) {
            List<String> lines = SimplePdf.wrap(row[1], Font.REGULAR, 10, valueWidth);
            float h = Math.max(20, lines.size() * 12.5f + 9);
            f.ensure(h + 2);
            f.page.rect(LEFT, f.y, LABEL_WIDTH, h, PANEL);
            f.page.strokeRect(LEFT, f.y, RIGHT - LEFT, h, BORDER, 0.6f);
            f.page.line(LEFT + LABEL_WIDTH, f.y, LEFT + LABEL_WIDTH, f.y + h, BORDER, 0.6f);
            f.page.text(LEFT + 8, f.y + 13.5f, row[0], Font.BOLD, 9.5f, NAVY);
            float y = f.y + 13.5f;
            for (String line : lines) {
                f.page.text(LEFT + LABEL_WIDTH + 8, y, line, Font.REGULAR, 10, TEXT);
                y += 12.5f;
            }
            f.y += h;
        }
        f.y += 4;
    }

    private static void labTable(DocumentFrame f, List<LabValue> values) {
        if (values == null || values.isEmpty()) {
            f.page.text(LEFT + 4, f.y + 10, "Aucun résultat d'analyse validé associé au dossier.", Font.ITALIC, 9.5f, MUTED);
            f.y += 18;
            return;
        }
        float[] x = {LEFT, LEFT + 180, LEFT + 255, LEFT + 315, LEFT + 435};
        String[] heads = {"Analyse", "Résultat", "Unité", "Référence labo.", "Date"};
        f.ensure(40);
        f.page.rect(LEFT, f.y, RIGHT - LEFT, 18, PANEL);
        f.page.strokeRect(LEFT, f.y, RIGHT - LEFT, 18, BORDER, 0.6f);
        for (int i = 0; i < heads.length; i++) {
            f.page.text(x[i] + 6, f.y + 12.5f, heads[i], Font.BOLD, 9, NAVY);
        }
        f.y += 18;
        for (LabValue v : values) {
            f.ensure(20);
            f.page.strokeRect(LEFT, f.y, RIGHT - LEFT, 18, BORDER, 0.6f);
            f.page.text(x[0] + 6, f.y + 12.5f, text(v.label()), Font.REGULAR, 9.5f, TEXT);
            f.page.text(x[1] + 6, f.y + 12.5f, text(v.value()), Font.BOLD, 9.5f, BLUE);
            f.page.text(x[2] + 6, f.y + 12.5f, text(v.unit()), Font.REGULAR, 9.5f, TEXT);
            f.page.text(x[3] + 6, f.y + 12.5f, text(v.reference()), Font.REGULAR, 9, MUTED);
            f.page.text(x[4] + 6, f.y + 12.5f, date(v.date()), Font.REGULAR, 9, MUTED);
            f.y += 18;
        }
        f.y += 4;
    }

    private static void signature(DocumentFrame f, ReportDoc d) {
        f.ensure(100);
        f.y += 8;
        float top = f.y;
        f.page.text(LEFT + 4, top + 16, "Fait le " + date(d.date()), Font.REGULAR, 10, TEXT);
        f.page.text(LEFT + 4, top + 32, d.cabinet().doctorName(), Font.BOLD, 11.5f, NAVY);
        if (has(d.cabinet().specialty())) {
            f.page.text(LEFT + 4, top + 46, d.cabinet().specialty(), Font.ITALIC, 9.5f, BLUE);
        }
        f.page.textCentered(430, top + 14, "Signature et Cachet", Font.BOLD, 12, NAVY);
        f.page.roundRect(335, top + 22, 190, 56, 10, -1, BLUE, 0.9f, true);
        f.page.textCentered(430, top + 54, "Cachet du Médecin", Font.ITALIC, 11, 0x6C8FC0);
        f.y = top + 86;
    }
}
