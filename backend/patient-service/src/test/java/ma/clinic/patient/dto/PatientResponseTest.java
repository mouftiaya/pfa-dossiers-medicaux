package ma.clinic.patient.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;

import ma.clinic.patient.model.DiabetesType;
import ma.clinic.patient.model.Patient;
import org.junit.jupiter.api.Test;

class PatientResponseTest {

    @Test
    void copiesEveryFieldOfThePatientFile() {
        Patient p = new Patient();
        p.setFirstName("Sara");
        p.setLastName("Alaoui");
        p.setDateOfBirth(LocalDate.of(1980, 5, 3));
        p.setGender("F");
        p.setPregnant(true);
        p.setDiabetesType(DiabetesType.values()[0]);
        p.setMedicalConditions("Hypertension");
        p.setEmergencyContactName("Karim Alaoui");
        p.setEmergencyContactPhone("0600000000");
        p.setEmergencyContactRelation("Époux");
        PatientResponse r = PatientResponse.from(p);
        assertEquals("Sara", r.firstName());
        assertEquals(Boolean.TRUE, r.pregnant());
        assertEquals("Hypertension", r.medicalConditions());
        assertEquals("Karim Alaoui", r.emergencyContactName());
        assertEquals("Époux", r.emergencyContactRelation());
    }

    @Test
    void existingFilesWithoutTheNewFieldsStillMap() {
        Patient p = new Patient(); // columns added in version 8 are empty for older rows
        p.setFirstName("Omar");
        p.setLastName("Idrissi");
        p.setDateOfBirth(LocalDate.of(1970, 1, 1));
        PatientResponse r = PatientResponse.from(p);
        assertNull(r.medicalConditions());
        assertNull(r.emergencyContactName());
    }
}
