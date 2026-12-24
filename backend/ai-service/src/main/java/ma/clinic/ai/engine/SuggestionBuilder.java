package ma.clinic.ai.engine;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import ma.clinic.ai.client.ResultsClient.IntervalSnapshot;
import ma.clinic.ai.client.ResultsClient.InterpretationSnapshot;
import ma.clinic.ai.client.ResultsClient.ResultSnapshot;
import ma.clinic.ai.client.ResultsClient.ValueSnapshot;
import ma.clinic.ai.dto.AiDtos.AbnormalValue;
import ma.clinic.ai.dto.AiDtos.StructuredSuggestion;
import ma.clinic.ai.glucose.GlucoseWindow;

/**
 * Builds the structured suggestion shown to the doctor. Pure and deterministic (no model, no network): every sentence
 * comes from a visible rule and from the interpretation already computed by results-service, which keeps the laboratory
 * reference interval, the patient's therapeutic target and the critical limits apart. Nothing here is a diagnosis, a
 * prescription or a treatment change: the wording only points to what the doctor may want to look at.
 */
public final class SuggestionBuilder {

    private static final String DISCLAIMER = "Suggestion indicative produite par des règles : elle ne constitue ni un "
            + "diagnostic ni une prescription. La décision médicale appartient au médecin.";
    private static final int MIN_WEEK_READINGS = 5;

    private SuggestionBuilder() {
    }

    public static StructuredSuggestion build(ResultSnapshot current, List<ResultSnapshot> allResultsOfPatient,
                                             GlucoseWindow glucose) {
        List<String> findings = new ArrayList<>();
        List<AbnormalValue> abnormal = new ArrayList<>();
        List<String> significance = new ArrayList<>();
        List<String> questions = new ArrayList<>();
        List<String> followUp = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        List<String> limitations = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        List<String> trends = new ArrayList<>();

        warnings.add(DISCLAIMER);
        int analysed = 0;
        int critical = 0;
        boolean unreviewedInterval = false;

        for (ValueSnapshot v : current.values()) {
            InterpretationSnapshot i = v.interpretation();
            String label = v.parameter().label();
            if (v.value() == null || "INVALID".equals(v.flag()) || isTechnical(i)) {
                limitations.add(label + " : valeur non interprétée (format ou unité à corriger).");
                continue;
            }
            analysed++;
            boolean hasTarget = i != null && ("WITHIN_CLINICAL_TARGET".equals(i.targetStatus())
                    || "OUTSIDE_CLINICAL_TARGET".equals(i.targetStatus()));
            IntervalSnapshot used = i == null ? null : (hasTarget ? i.target() : i.reference());
            if (used != null && !used.clinicianReviewed()) {
                unreviewedInterval = true;
            }
            boolean outside;
            String side;
            if (i == null) { // older results-service: only the compatibility flag is known
                outside = v.flag() != null && !"NORMAL".equals(v.flag());
                side = v.flag() != null && v.flag().endsWith("LOW") ? "LOW" : "HIGH";
            } else if (hasTarget) {
                outside = "OUTSIDE_CLINICAL_TARGET".equals(i.targetStatus());
                side = i.targetSide();
            } else {
                outside = "OUTSIDE_REFERENCE_RANGE".equals(i.referenceStatus());
                side = i.referenceSide();
            }
            boolean isCritical = i != null && i.critical();
            if (isCritical) {
                critical++;
                String cs = i.criticalSide() == null ? side : i.criticalSide();
                warnings.add("Valeur critique " + sideWord(cs) + " pour " + label + " (" + fmt(v.value()) + " "
                        + v.parameter().unit() + ") : vérification médicale prioritaire (règle déterministe).");
                questions.add("La valeur critique de " + label + " est-elle confirmée (nouveau prélèvement, "
                        + "symptômes cliniques) ?");
            }
            if (i != null && i.requiresVerification() && !isCritical) {
                warnings.add(label + " : à vérifier avant de s'appuyer sur la valeur.");
            }
            if (i != null && i.messages() != null) {
                for (String m : i.messages()) {
                    if (m != null && !m.startsWith("Valeur critique")) {
                        limitations.add(label + " : " + m);
                    }
                }
            }
            if (outside || isCritical) {
                abnormal.add(new AbnormalValue(v.parameter().code(), label, v.value(), v.parameter().unit(),
                        v.flag()));
                findings.add(describe(v, used, hasTarget, side));
                significance.add(significance(v.parameter().code(), label, side));
                followUp.add("Suivi de " + label + " au prochain bilan.");
            } else if (i != null && hasTarget && "OUTSIDE_REFERENCE_RANGE".equals(i.referenceStatus())) {
                // The distinction the project is built on: outside the healthy reference but inside this patient's target
                findings.add(label + " : " + fmt(v.value()) + " " + v.parameter().unit()
                        + " — hors de l'intervalle de référence mais dans l'objectif thérapeutique de ce patient.");
            }
        }

        addGlycemicQuestions(abnormal, questions);
        trends.addAll(trends(current, allResultsOfPatient));
        if (trends.isEmpty()) {
            limitations.add("Aucun résultat validé antérieur comparable : pas de tendance calculée.");
        }

        if (current.patientContext() == null || !current.patientContext().available()) {
            missing.add("Informations du patient indisponibles (âge, sexe, type de diabète, grossesse) : les "
                    + "intervalles et objectifs génériques sont utilisés.");
        } else if (current.patientContext().age() == null) {
            missing.add("Âge du patient non renseigné.");
        }
        addGlucoseContext(glucose, findings, missing);
        if (unreviewedInterval) {
            limitations.add("Certains intervalles ou objectifs utilisés n'ont pas encore été confirmés par le médecin "
                    + "du cabinet.");
        }
        limitations.add("L'analyse ne porte que sur les paramètres de ce bilan ; elle ne remplace pas l'examen clinique.");

        String summary = analysed == 0
                ? "Aucune valeur interprétable dans ce résultat."
                : analysed + " paramètre(s) analysé(s), " + abnormal.size() + " hors plage"
                        + (critical > 0 ? ", dont " + critical + " valeur(s) critique(s)" : "") + ".";
        return new StructuredSuggestion(summary, findings, abnormal, significance, trends, distinct(questions),
                distinct(followUp), distinct(warnings), distinct(limitations), distinct(missing));
    }

    /** Share of the key parameters present: HbA1c 50 %, glycemia 30 %, any other parameter 20 %. NOT a probability. */
    public static double completeness(ResultSnapshot current) {
        Map<String, ValueSnapshot> byCode = new HashMap<>();
        for (ValueSnapshot v : current.values()) {
            if (!"INVALID".equals(v.flag()) && !isTechnical(v.interpretation())) {
                byCode.put(v.parameter().code(), v);
            }
        }
        boolean hba1c = byCode.containsKey("HBA1C");
        boolean glycemia = byCode.containsKey("GLYCEMIA");
        int others = byCode.size() - (hba1c ? 1 : 0) - (glycemia ? 1 : 0);
        return (hba1c ? 0.5 : 0.0) + (glycemia ? 0.3 : 0.0) + (others > 0 ? 0.2 : 0.0);
    }

    /** Plain text kept in the legacy "suggestedDiagnosis" field so the existing screens still show something readable. */
    public static String render(StructuredSuggestion s) {
        StringBuilder sb = new StringBuilder(s.summary());
        append(sb, "Constats", s.findings());
        append(sb, "Portée clinique possible (à apprécier par le médecin)", s.clinicalSignificance());
        append(sb, "Évolution", s.trends());
        append(sb, "Questions pour le médecin", s.questionsForDoctor());
        append(sb, "Avertissements", s.warnings());
        String text = sb.toString();
        return text.length() > 3000 ? text.substring(0, 2997) + "..." : text;
    }

    // ------------------------------------------------------------------ helpers

    private static void append(StringBuilder sb, String title, List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        sb.append("\n\n").append(title).append(" :");
        for (String l : lines) {
            sb.append("\n- ").append(l);
        }
    }

    private static boolean isTechnical(InterpretationSnapshot i) {
        return i != null && i.technicalStatus() != null;
    }

    private static String describe(ValueSnapshot v, IntervalSnapshot used, boolean hasTarget, String side) {
        String basis = hasTarget ? "objectif thérapeutique" : "intervalle de référence";
        String range = used == null ? "" : " (" + basis + " " + range(used) + ")";
        return v.parameter().label() + " : " + fmt(v.value()) + " " + v.parameter().unit() + " — "
                + sideWord(side) + " par rapport à l'" + (hasTarget ? "objectif thérapeutique" : "intervalle de référence")
                + range + ".";
    }

    private static String range(IntervalSnapshot r) {
        if (r.min() != null && r.max() != null) {
            return fmt(r.min()) + " – " + fmt(r.max());
        }
        return r.max() != null ? "≤ " + fmt(r.max()) : "≥ " + fmt(r.min());
    }

    private static String sideWord(String side) {
        return "LOW".equals(side) ? "inférieur" : "supérieur";
    }

    /** Generic, cautious notes: what the value may be worth looking at, never a diagnosis. */
    private static String significance(String code, String label, String side) {
        boolean low = "LOW".equals(side);
        return switch (code) {
            case "HBA1C" -> low
                    ? label + " basse : à confronter aux épisodes d'hypoglycémie éventuels."
                    : label + " au-dessus de l'objectif : reflète l'équilibre glycémique moyen des 2 à 3 derniers mois, "
                            + "à discuter avec le patient.";
            case "GLYCEMIA" -> low
                    ? "Glycémie basse : à rapprocher du traitement, des repas et de l'activité physique."
                    : "Glycémie au-dessus de la plage : à rapprocher du moment du prélèvement (à jeun ou non).";
            case "LDL", "TRIGLYCERIDES", "CHOL_TOTAL" -> label + " élevé : à replacer dans le risque cardiovasculaire "
                    + "global du patient.";
            case "HDL" -> label + (low ? " bas : " : " élevé : ") + "à replacer dans le bilan lipidique d'ensemble.";
            case "CREATININE" -> label + (low ? " basse" : " élevée")
                    + " : dépend du sexe, de l'âge et de la masse musculaire ; fonction rénale à apprécier avec le contexte.";
            default -> label + (low ? " basse" : " élevée") + " : à confronter au contexte clinique.";
        };
    }

    private static void addGlycemicQuestions(List<AbnormalValue> abnormal, List<String> questions) {
        for (AbnormalValue a : abnormal) {
            if ("HBA1C".equals(a.code()) || "GLYCEMIA".equals(a.code())) {
                questions.add("Le suivi du traitement et du rythme des repas mérite-t-il d'être réévalué avec le patient ?");
            }
            if ("GLYCEMIA".equals(a.code()) && a.flag() != null && a.flag().endsWith("LOW")) {
                questions.add("Des hypoglycémies symptomatiques ont-elles été rapportées ?");
            }
            if ("CREATININE".equals(a.code())) {
                questions.add("Les traitements en cours sont-ils compatibles avec la fonction rénale observée ?");
            }
        }
    }

    private static void addGlucoseContext(GlucoseWindow g, List<String> findings, List<String> missing) {
        if (g == null) {
            missing.add("Suivi glycémique du patient indisponible.");
            return;
        }
        List<GlucoseWindow.Week> weeks = g.weeks() == null ? List.of() : g.weeks().stream()
                .filter(w -> w.count() >= MIN_WEEK_READINGS).toList();
        if (weeks.isEmpty()) {
            missing.add("Pas assez de mesures glycémiques récentes pour un contexte fiable.");
            return;
        }
        double above = weeks.stream().mapToDouble(w -> w.percentAboveTarget() == null ? 0 : w.percentAboveTarget()).average().orElse(0);
        double below = weeks.stream().mapToDouble(w -> w.percentBelowLow() == null ? 0 : w.percentBelowLow()).average().orElse(0);
        findings.add(String.format(Locale.FRANCE,
                "Suivi glycémique récent (%d semaine(s) évaluable(s), pourcentages agrégés) : %.0f %% des mesures "
                        + "au-dessus de la cible, %.0f %% en dessous du seuil bas.", weeks.size(), above, below));
    }

    /** Compares each value with the same parameter in the most recent earlier VALIDATED result. */
    static List<String> trends(ResultSnapshot current, List<ResultSnapshot> all) {
        List<String> out = new ArrayList<>();
        if (all == null || current.resultDate() == null) {
            return out;
        }
        List<ResultSnapshot> earlier = all.stream()
                .filter(r -> "VALIDATED".equals(r.status()) && r.resultDate() != null && r.values() != null
                        && !r.id().equals(current.id()) && r.resultDate().isBefore(current.resultDate()))
                .sorted(Comparator.comparing((ResultSnapshot r) -> r.resultDate()).reversed())
                .toList();
        for (ValueSnapshot v : current.values()) {
            if (v.value() == null || isTechnical(v.interpretation())) {
                continue;
            }
            for (ResultSnapshot r : earlier) {
                ValueSnapshot before = r.values().stream()
                        .filter(x -> x.parameter() != null && x.parameter().code().equals(v.parameter().code()) && x.value() != null)
                        .findFirst().orElse(null);
                if (before != null) {
                    out.add(trendLine(v, before, r.resultDate()));
                    break;
                }
            }
        }
        return out;
    }

    private static String trendLine(ValueSnapshot now, ValueSnapshot before, LocalDate date) {
        InterpretationSnapshot i = now.interpretation();
        IntervalSnapshot range = null;
        if (i != null) {
            boolean target = "WITHIN_CLINICAL_TARGET".equals(i.targetStatus()) || "OUTSIDE_CLINICAL_TARGET".equals(i.targetStatus());
            range = target ? i.target() : i.reference();
        }
        String base = now.parameter().label() + " : " + fmt(before.value()) + " (" + date + ") → " + fmt(now.value())
                + " " + now.parameter().unit();
        if (range == null) {
            return base + " (pas d'intervalle applicable pour juger l'évolution).";
        }
        double dBefore = distance(before.value(), range);
        double dNow = distance(now.value(), range);
        if (dBefore == 0 && dNow == 0) {
            return base + " : stable, dans la plage.";
        }
        if (Math.abs(dNow - dBefore) < 1e-9) {
            return base + " : inchangé par rapport à la plage.";
        }
        return base + (dNow < dBefore ? " : amélioration (se rapproche de la plage)."
                : " : aggravation (s'éloigne de la plage).");
    }

    /** How far a value is outside [min, max]; 0 when inside. */
    static double distance(double value, IntervalSnapshot r) {
        double d = 0;
        if (r.min() != null && value < r.min()) {
            d = r.min() - value;
        }
        if (r.max() != null && value > r.max()) {
            d = value - r.max();
        }
        return d;
    }

    static String fmt(Double d) {
        if (d == null) {
            return "?";
        }
        String s = String.format(Locale.FRANCE, "%.2f", d);
        if (s.contains(",")) {
            s = s.replaceAll("0+$", "").replaceAll(",$", "");
        }
        return s;
    }

    private static List<String> distinct(List<String> in) {
        return in.stream().distinct().toList();
    }
}
