package ma.clinic.patient.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import ma.clinic.patient.service.AllergyRules.Input;
import org.junit.jupiter.api.Test;

class AllergyRulesTest {

    private static Input in(String code, String name) {
        return new Input(code, name, null, null, null);
    }

    private static boolean rejected(String status, List<Input> inputs) {
        try {
            AllergyRules.normalize(status, inputs);
            return false;
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    @Test
    void noAllergySelectedMeansInformationNotCollected() {
        AllergyRules.Result r = AllergyRules.normalize(null, null);
        assertEquals("UNKNOWN", r.status());
        assertTrue(r.entries().isEmpty());
        assertEquals("", r.summary());
    }

    @Test
    void explicitNoKnownAllergyIsDifferentFromUnknown() {
        assertEquals("NONE_KNOWN", AllergyRules.normalize("NONE_KNOWN", List.of()).status());
        assertTrue(rejected("NONE_KNOWN", List.of(in("LATEX", null))), "contradiction must be refused");
        assertTrue(rejected("KNOWN", List.of()), "KNOWN needs at least one allergy");
    }

    @Test
    void oneAllergyFromTheCatalogue() {
        AllergyRules.Result r = AllergyRules.normalize(null, List.of(in("penicillin", "ignored name")));
        assertEquals("KNOWN", r.status());
        assertEquals(1, r.entries().size());
        assertEquals("PENICILLIN", r.entries().get(0).code());
        assertEquals("Pénicilline", r.entries().get(0).name()); // the catalogue label wins over the typed text
        assertEquals("MEDICAMENTS", r.entries().get(0).category());
        assertEquals(false, r.entries().get(0).confirmed()); // patient-reported unless stated
    }

    @Test
    void severalAllergiesAreKeptAndDuplicatesCollapsed() {
        AllergyRules.Result r = AllergyRules.normalize(null, List.of(in("PEANUTS", null), in("POLLEN", null),
                in("PEANUTS", null), new Input("LATEX", null, "urticaire", "mild", true)));
        assertEquals(3, r.entries().size());
        assertEquals("Arachides, Pollen, Latex", r.summary());
        assertEquals("MILD", r.entries().get(2).severity());
        assertEquals(true, r.entries().get(2).confirmed());
    }

    @Test
    void allergyNotInTheCatalogue() {
        AllergyRules.Result r = AllergyRules.normalize(null, List.of(in(null, "Kiwi"), in("OTHER", "Cannelle"),
                in("ANTIBIOTIC_OTHER", "Cefixime")));
        assertEquals(3, r.entries().size());
        assertEquals("Kiwi", r.entries().get(0).name());
        assertEquals("AUTRES", r.entries().get(0).category());
        assertEquals("Cannelle", r.entries().get(1).name());
        assertEquals("Autres antibiotiques : Cefixime", r.entries().get(2).name());
        assertTrue(rejected(null, List.of(in(null, "  "))), "free text allergy needs a name");
        assertTrue(rejected(null, List.of(in("OTHER", null))), "'Autre' needs a name");
    }

    @Test
    void invalidSeverityOrStatusIsRefused() {
        assertTrue(rejected(null, List.of(new Input("LATEX", null, null, "HUGE", null))));
        assertTrue(rejected("MAYBE", List.of()));
    }

    @Test
    void catalogueHasTheFourCategoriesAndUniqueCodes() {
        var entries = AllergyCatalogue.entries();
        assertEquals((long) entries.size(), entries.stream().map(AllergyCatalogue.Entry::code).distinct().count());
        assertEquals(4L, entries.stream().map(AllergyCatalogue.Entry::category).distinct().count());
    }
}
