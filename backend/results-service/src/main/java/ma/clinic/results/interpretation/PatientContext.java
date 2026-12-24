package ma.clinic.results.interpretation;

import java.time.LocalDate;
import java.time.Period;

/**
 * What the interpretation needs to know about the patient. Every field can be unknown (null): an unknown
 * field never matches a rule that depends on it, so no target is ever guessed.
 *
 * @param pregnant TRUE / FALSE as recorded in the patient file, null = not recorded
 * @param diabetesType TYPE_1, TYPE_2, GESTATIONAL, OTHER or null
 * @param available false when patient-service could not be reached
 */
public record PatientContext(LocalDate birthDate, Sex sex, String diabetesType, Boolean pregnant, boolean available) {

    public static PatientContext unavailable() {
        return new PatientContext(null, null, null, null, false);
    }

    /** Age in whole years on the given date, or null when the birth date is unknown. */
    public Integer ageAt(LocalDate date) {
        if (birthDate == null || date == null || birthDate.isAfter(date)) {
            return null;
        }
        return Period.between(birthDate, date).getYears();
    }

    /** True when the patient is known not to be pregnant: recorded as such, or a man. Unknown is NOT "not pregnant". */
    public boolean knownNotPregnant() {
        return Boolean.FALSE.equals(pregnant) || (pregnant == null && sex == Sex.M);
    }

    public boolean knownPregnant() {
        return Boolean.TRUE.equals(pregnant);
    }
}
