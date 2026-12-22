package ma.clinic.consultation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Identity of the cabinet printed on the three documents (prefix "cabinet" in application.yml, overridable with
 * environment variables). The defaults are only placeholders: set the real doctor, address and contact details.
 * The registration number and the Arabic line are optional and printed only when configured.
 */
@Component
@ConfigurationProperties(prefix = "cabinet")
public class CabinetProperties {

    private String name = "Cabinet de Diabétologie";
    private String tagline = "Santé • Équilibre • Bien-être";
    private String doctorName = "Dr. A. MOUFTI";
    private String specialty = "Médecin Spécialiste en Diabétologie";
    private String registrationNumber = "";
    private String address = "123, Avenue Hassan II, Casablanca";
    private String phone = "05 22 11 22 33";
    private String email = "cabinet.diabeto@gmail.com";
    private String arabicLine = "";

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTagline() { return tagline; }
    public void setTagline(String tagline) { this.tagline = tagline; }
    public String getDoctorName() { return doctorName; }
    public void setDoctorName(String doctorName) { this.doctorName = doctorName; }
    public String getSpecialty() { return specialty; }
    public void setSpecialty(String specialty) { this.specialty = specialty; }
    public String getRegistrationNumber() { return registrationNumber; }
    public void setRegistrationNumber(String registrationNumber) { this.registrationNumber = registrationNumber; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getArabicLine() { return arabicLine; }
    public void setArabicLine(String arabicLine) { this.arabicLine = arabicLine; }
}
