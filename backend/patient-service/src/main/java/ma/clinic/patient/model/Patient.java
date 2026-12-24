package ma.clinic.patient.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.CascadeType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "patients", uniqueConstraints = @jakarta.persistence.UniqueConstraint(name = "uk_patients_cin", columnNames = "cin"))
public class Patient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(nullable = false)
    private LocalDate dateOfBirth;

    private String gender;

    private String phone;

    /** Optional: used by the notification service to contact the patient. */
    private String email;

    @Enumerated(EnumType.STRING)
    private DiabetesType diabetesType;

    /**
     * Pregnancy status (women only). null = not recorded: the results service then never applies a pregnancy-dependent
     * therapeutic target, it asks for the information instead of assuming.
     */
    private Boolean pregnant;

    @Column(length = 1000)
    private String allergies;

    @Column(length = 4000)
    private String medicalHistory;

    // --- Added in version 8 (nullable columns: existing patient files are untouched) ---

    /** Chronic conditions other than diabetes (free text, written by the medical staff). */
    @Column(length = 1000)
    private String medicalConditions;

    @Column(length = 150)
    private String emergencyContactName;

    @Column(length = 30)
    private String emergencyContactPhone;

    @Column(length = 50)
    private String emergencyContactRelation;

    // --- Added in version 10 (nullable columns: existing patient files are untouched) ---

    /** National ID card number, normalised (upper case, no spaces); null when not provided, so it never collides. */
    @Column(length = 30)
    private String cin;

    /** UNKNOWN (not collected yet), NONE_KNOWN (explicitly none) or KNOWN. null on older rows = UNKNOWN. */
    @Column(length = 20)
    private String allergyStatus;

    @OneToMany(mappedBy = "patient", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<PatientAllergy> allergyEntries = new ArrayList<>();

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getGender() {
        return gender;
    }

    public void setGender(String gender) {
        this.gender = gender;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public DiabetesType getDiabetesType() {
        return diabetesType;
    }

    public void setDiabetesType(DiabetesType diabetesType) {
        this.diabetesType = diabetesType;
    }

    public Boolean getPregnant() {
        return pregnant;
    }

    public void setPregnant(Boolean pregnant) {
        this.pregnant = pregnant;
    }

    public String getAllergies() {
        return allergies;
    }

    public void setAllergies(String allergies) {
        this.allergies = allergies;
    }

    public String getMedicalHistory() {
        return medicalHistory;
    }

    public void setMedicalHistory(String medicalHistory) {
        this.medicalHistory = medicalHistory;
    }

    public String getMedicalConditions() {
        return medicalConditions;
    }

    public void setMedicalConditions(String medicalConditions) {
        this.medicalConditions = medicalConditions;
    }

    public String getEmergencyContactName() {
        return emergencyContactName;
    }

    public void setEmergencyContactName(String emergencyContactName) {
        this.emergencyContactName = emergencyContactName;
    }

    public String getEmergencyContactPhone() {
        return emergencyContactPhone;
    }

    public void setEmergencyContactPhone(String emergencyContactPhone) {
        this.emergencyContactPhone = emergencyContactPhone;
    }

    public String getEmergencyContactRelation() {
        return emergencyContactRelation;
    }

    public void setEmergencyContactRelation(String emergencyContactRelation) {
        this.emergencyContactRelation = emergencyContactRelation;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public String getCin() {
        return cin;
    }

    public void setCin(String cin) {
        this.cin = cin;
    }

    public String getAllergyStatus() {
        return allergyStatus == null ? "UNKNOWN" : allergyStatus;
    }

    public void setAllergyStatus(String allergyStatus) {
        this.allergyStatus = allergyStatus;
    }

    public List<PatientAllergy> getAllergyEntries() {
        return allergyEntries;
    }

    /** Replaces the whole list (orphans are deleted); the entries keep their back-reference to this patient. */
    public void replaceAllergyEntries(List<PatientAllergy> entries) {
        allergyEntries.clear();
        for (PatientAllergy a : entries) {
            a.setPatient(this);
            allergyEntries.add(a);
        }
    }
}
