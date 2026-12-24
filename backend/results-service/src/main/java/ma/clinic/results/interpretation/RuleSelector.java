package ma.clinic.results.interpretation;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

/**
 * Picks the rule that applies to a patient. A rule applies only if EVERY condition it states is known and met:
 * an unknown patient field (birth date, sex, diabetes type, pregnancy) never matches a rule that needs it.
 * Among the rules that apply, the most specific one wins (most conditions), then the most recent version.
 */
public final class RuleSelector {

    private static final int EXACT_TYPE_WEIGHT = 100;

    private RuleSelector() {
    }

    public static ReferenceRule selectReference(List<ReferenceRule> rules, PatientContext ctx, LocalDate date) {
        return rules.stream()
                .filter(r -> score(null, r.ageMin(), r.ageMax(), r.sex(), r.pregnant(), r.effectiveFrom(), r.effectiveTo(), ctx, date) >= 0)
                .max(Comparator
                        .comparingInt((ReferenceRule r) -> score(null, r.ageMin(), r.ageMax(), r.sex(), r.pregnant(), r.effectiveFrom(), r.effectiveTo(), ctx, date))
                        .thenComparing(ReferenceRule::effectiveFrom, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(ReferenceRule::id, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);
    }

    public static TargetRule selectTarget(List<TargetRule> rules, PatientContext ctx, LocalDate date) {
        return rules.stream()
                .filter(r -> score(r.diabetesType(), r.ageMin(), r.ageMax(), r.sex(), r.pregnant(), r.effectiveFrom(), r.effectiveTo(), ctx, date) >= 0)
                .max(Comparator
                        .comparingInt((TargetRule r) -> score(r.diabetesType(), r.ageMin(), r.ageMax(), r.sex(), r.pregnant(), r.effectiveFrom(), r.effectiveTo(), ctx, date))
                        .thenComparing(TargetRule::effectiveFrom, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(TargetRule::id, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);
    }

    /** The individual target in force on the date (the most recent version wins). */
    public static IndividualTarget selectIndividual(List<IndividualTarget> targets, LocalDate date) {
        return targets.stream()
                .filter(t -> inWindow(t.effectiveFrom(), t.effectiveTo(), date))
                .max(Comparator
                        .comparing(IndividualTarget::effectiveFrom, Comparator.nullsFirst(Comparator.naturalOrder()))
                        .thenComparing(IndividualTarget::id, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);
    }

    /** -1 = does not apply, otherwise the number of conditions the rule states (and the patient meets). */
    static int score(String diabetesType, Integer ageMin, Integer ageMax, Sex sex, Boolean pregnant,
                     LocalDate from, LocalDate to, PatientContext ctx, LocalDate date) {
        if (!inWindow(from, to, date)) {
            return -1;
        }
        int specificity = 0;
        if (diabetesType != null) {
            if (TargetRule.ANY_DIABETES.equals(diabetesType)) {
                if (ctx.diabetesType() == null) {
                    return -1; // a diabetes target never applies to a patient whose diabetes type is not recorded
                }
                specificity++;
            } else {
                if (!diabetesType.equals(ctx.diabetesType())) {
                    return -1;
                }
                specificity += EXACT_TYPE_WEIGHT; // a rule written for this exact type beats the more general ones
            }
        }
        if (ageMin != null || ageMax != null) {
            Integer age = ctx.ageAt(date);
            if (age == null || (ageMin != null && age < ageMin) || (ageMax != null && age > ageMax)) {
                return -1;
            }
            specificity++;
        }
        if (sex != null) {
            if (ctx.sex() != sex) {
                return -1;
            }
            specificity++;
        }
        if (pregnant != null) {
            boolean met = pregnant ? ctx.knownPregnant() : ctx.knownNotPregnant();
            if (!met) {
                return -1;
            }
            specificity++;
        }
        return specificity;
    }

    static boolean inWindow(LocalDate from, LocalDate to, LocalDate date) {
        if (date == null) {
            return true;
        }
        return (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
    }
}
