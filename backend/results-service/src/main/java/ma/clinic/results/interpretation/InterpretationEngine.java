package ma.clinic.results.interpretation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import ma.clinic.results.model.ValueFlag;

/**
 * Context-aware interpretation of one lab value. Pure logic (no database, no Spring): every rule is passed in,
 * so it is fully unit-tested. The sequence:
 *
 *  1. technical validation   (number? supported unit? possible value?)           -> INVALID_FORMAT / UNIT_MISMATCH
 *  2. biological reference   (laboratory interval first, else catalogue interval) -> WITHIN / OUTSIDE_REFERENCE_RANGE
 *  3. clinical target        (individual target, else general guideline rule)     -> WITHIN / OUTSIDE_CLINICAL_TARGET
 *                                                                                    or NO_APPLICABLE_TARGET (never invented)
 *  4. critical thresholds    (individual, else guideline rule, else catalogue)    -> CRITICAL_VALUE (a medical alert, not an error)
 *  5. final classification   (priority: technical > critical > verification > target > reference)
 *
 * A value outside the healthy reference interval is NEVER invalid because of that: only an impossible value is.
 */
public final class InterpretationEngine {

    private InterpretationEngine() {
    }

    public static Interpretation interpret(Measurement m, ParameterLimits lim, PatientContext ctx, LocalDate date,
                                           List<ReferenceRule> referenceRules, List<TargetRule> targetRules,
                                           List<IndividualTarget> individualTargets) {
        List<String> messages = new ArrayList<>();
        Double v = m.value();

        // ---- 1. technical validation ----
        ResultStatus technical = null;
        if (v == null || v.isNaN() || v.isInfinite() || v < 0) {
            technical = ResultStatus.INVALID_FORMAT;
            messages.add("Valeur non numérique ou négative : à corriger.");
        } else if (!m.unitSupported()) {
            technical = ResultStatus.UNIT_MISMATCH;
            messages.add("Unité « " + m.enteredUnit() + " » non prise en charge pour " + lim.label()
                    + " (unités acceptées : " + String.join(", ", lim.supportedUnits()) + ") : à corriger.");
        } else if ((lim.validMin() != null && v < lim.validMin()) || (lim.validMax() != null && v > lim.validMax())) {
            technical = ResultStatus.INVALID_FORMAT;
            messages.add("Valeur impossible (plage plausible " + fmt(lim.validMin()) + " – " + fmt(lim.validMax())
                    + " " + lim.unit() + ") : erreur de saisie ou d'extraction probable.");
        }

        // ---- 2. biological reference interval (display even when the value is technically invalid) ----
        boolean requiresVerification = false;
        Interval reference = null;
        if (m.labRefMin() != null || m.labRefMax() != null) {
            if (m.labRefMin() != null && m.labRefMax() != null && m.labRefMin() > m.labRefMax()) {
                messages.add("L'intervalle de référence lu sur le document est incohérent : à vérifier.");
                requiresVerification = true;
            } else {
                reference = new Interval(m.labRefMin(), m.labRefMax(), "LAB_REPORT",
                        m.labRefText() != null ? m.labRefText() : "Intervalle imprimé sur le compte rendu du laboratoire",
                        "Compte rendu du laboratoire", null, true);
            }
        }
        if (reference == null) {
            ReferenceRule rule = RuleSelector.selectReference(referenceRules, ctx, date);
            if (rule != null) {
                reference = new Interval(rule.min(), rule.max(), "CATALOGUE", rule.population(),
                        rule.source(), rule.version(), rule.clinicianReviewed());
            } else if (ctx.ageAt(date) == null && (lim.legacyRefMin() != null || lim.legacyRefMax() != null)) {
                reference = new Interval(lim.legacyRefMin(), lim.legacyRefMax(), "CATALOGUE_GENERAL",
                        "Adulte (âge du patient inconnu)", "Catalogue du cabinet", null, false);
                messages.add("Âge du patient inconnu : l'intervalle adulte du catalogue est affiché.");
            }
        }

        // ---- 3. clinical target ----
        IndividualTarget individual = RuleSelector.selectIndividual(individualTargets, date);
        if (individual != null && individual.min() == null && individual.max() == null) {
            individual = null; // a target without any bound says nothing
        }
        TargetRule rule = RuleSelector.selectTarget(targetRules, ctx, date);
        Interval target = null;
        if (individual != null) {
            target = new Interval(individual.min(), individual.max(), "INDIVIDUAL", individual.note(),
                    "Objectif défini par le diabétologue" + (individual.setBy() == null ? "" : " (" + individual.setBy() + ")"),
                    individual.effectiveFrom() == null ? null : "depuis le " + individual.effectiveFrom(), true);
        } else if (rule != null) {
            target = new Interval(rule.min(), rule.max(), "GUIDELINE", rule.note(), rule.source(), rule.version(),
                    rule.clinicianReviewed());
        }

        // ---- 4. critical thresholds: individual > guideline rule > catalogue, side by side ----
        Double critLow = null;
        Double critHigh = null;
        String lowOrigin = null;
        String highOrigin = null;
        if (individual != null && individual.criticalLow() != null) {
            critLow = individual.criticalLow();
            lowOrigin = "INDIVIDUAL";
        } else if (rule != null && rule.criticalLow() != null) {
            critLow = rule.criticalLow();
            lowOrigin = "GUIDELINE";
        } else if (lim.criticalLow() != null) {
            critLow = lim.criticalLow();
            lowOrigin = "CATALOGUE";
        }
        if (individual != null && individual.criticalHigh() != null) {
            critHigh = individual.criticalHigh();
            highOrigin = "INDIVIDUAL";
        } else if (rule != null && rule.criticalHigh() != null) {
            critHigh = rule.criticalHigh();
            highOrigin = "GUIDELINE";
        } else if (lim.criticalHigh() != null) {
            critHigh = lim.criticalHigh();
            highOrigin = "CATALOGUE";
        }
        Interval criticalLimits = null;
        if (critLow != null || critHigh != null) {
            String origin = lowOrigin == null ? highOrigin
                    : (highOrigin == null || highOrigin.equals(lowOrigin)) ? lowOrigin : "MIXED";
            criticalLimits = new Interval(critLow, critHigh, origin, "Seuils critiques", null, null, true);
        }

        // ---- technical failure: nothing else can be concluded from this value ----
        if (technical != null) {
            return new Interpretation(technical, technical, null, null, null, null, false, null,
                    true, messages, reference, target, criticalLimits, ValueFlag.INVALID);
        }

        // ---- reference status ----
        ResultStatus referenceStatus = null;
        Side referenceSide = null;
        if (reference != null) {
            referenceSide = sideOutside(v, reference.min(), reference.max());
            referenceStatus = referenceSide == null ? ResultStatus.WITHIN_REFERENCE_RANGE : ResultStatus.OUTSIDE_REFERENCE_RANGE;
        }

        // ---- target status ----
        ResultStatus targetStatus;
        Side targetSide = null;
        if (target != null) {
            targetSide = sideOutside(v, target.min(), target.max());
            targetStatus = targetSide == null ? ResultStatus.WITHIN_CLINICAL_TARGET : ResultStatus.OUTSIDE_CLINICAL_TARGET;
        } else {
            targetStatus = ResultStatus.NO_APPLICABLE_TARGET;
            // A parameter that has no diabetes target at all (creatinine, lipids...) is simply compared with its
            // reference interval: nothing is missing from the patient file, so no "missing information" message.
            if (!targetRules.isEmpty()) {
                messages.add(explainMissingTarget(ctx, date));
            }
        }

        // ---- critical ----
        Side criticalSide = null;
        if (critLow != null && v < critLow) {
            criticalSide = Side.LOW;
        } else if (critHigh != null && v > critHigh) {
            criticalSide = Side.HIGH;
        }
        boolean critical = criticalSide != null;
        if (critical) {
            requiresVerification = true;
            messages.add("Valeur critique (" + (criticalSide == Side.LOW ? "basse" : "haute")
                    + ") : alerte médicale, à vérifier et à confirmer sans attendre.");
        }

        // ---- OCR uncertainty ----
        boolean uncertainExtraction = m.extracted() && m.extractionNotes() != null && !m.extractionNotes().isEmpty();
        if (uncertainExtraction) {
            requiresVerification = true;
            messages.addAll(m.extractionNotes());
        }

        // ---- 5. final classification ----
        ResultStatus status;
        if (critical) {
            status = ResultStatus.CRITICAL_VALUE;
        } else if (uncertainExtraction || requiresVerification) {
            status = ResultStatus.REQUIRES_VERIFICATION;
        } else if (target != null) {
            status = targetStatus;
        } else if (referenceStatus != null) {
            status = referenceStatus;
        } else {
            status = ResultStatus.NO_APPLICABLE_TARGET;
        }

        // Compatibility flag: critical, else clinical target when there is one, else reference interval
        ValueFlag flag;
        if (critical) {
            flag = criticalSide == Side.LOW ? ValueFlag.CRITICAL_LOW : ValueFlag.CRITICAL_HIGH;
        } else if (target != null) {
            flag = flagOf(targetSide);
        } else {
            flag = flagOf(referenceSide);
        }

        return new Interpretation(status, null, referenceStatus, referenceSide, targetStatus, targetSide,
                critical, criticalSide, requiresVerification, messages, reference, target, criticalLimits, flag);
    }

    private static Side sideOutside(double v, Double min, Double max) {
        if (min != null && v < min) {
            return Side.LOW;
        }
        if (max != null && v > max) {
            return Side.HIGH;
        }
        return null;
    }

    private static ValueFlag flagOf(Side side) {
        return side == null ? ValueFlag.NORMAL : side == Side.LOW ? ValueFlag.LOW : ValueFlag.HIGH;
    }

    /** Says WHY no target applies, so that the missing information can be filled in rather than guessed. */
    public static String explainMissingTarget(PatientContext ctx, LocalDate date) {
        if (!ctx.available()) {
            return "Dossier patient indisponible : aucune cible thérapeutique n'est appliquée.";
        }
        List<String> missing = new ArrayList<>();
        if (ctx.ageAt(date) == null) {
            missing.add("date de naissance");
        }
        if (ctx.diabetesType() == null) {
            missing.add("type de diabète");
        }
        if (ctx.sex() == null) {
            missing.add("sexe");
        }
        if (ctx.sex() == Sex.F && ctx.pregnant() == null) {
            missing.add("statut de grossesse");
        }
        if (!missing.isEmpty()) {
            return "Aucune cible thérapeutique applicable (information absente du dossier : "
                    + String.join(", ", missing) + ").";
        }
        return "Aucune cible thérapeutique validée ne s'applique à ce patient : le diabétologue peut en définir une.";
    }

    static String fmt(Double n) {
        if (n == null) {
            return "?";
        }
        return (n == Math.rint(n) ? String.valueOf(n.longValue()) : String.valueOf(n)).replace('.', ',');
    }
}
