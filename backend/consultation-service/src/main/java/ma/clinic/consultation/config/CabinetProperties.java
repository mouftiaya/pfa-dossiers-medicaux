package ma.clinic.consultation.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Identity of the cabinet printed on the three documents (prefix "cabinet" in application.yml, overridable with
 * environment variables). No real identity is built in: set the doctor, address and contact details in the configuration (an empty line is not printed).
 * The registration number and the Arabic line are optional and printed only when configured.
 */
@Component
@ConfigurationProperties(prefix = "cabinet")
public class CabinetProperties {

    private String name = "Cabinet de diabétologie";
    private String tagline = "";
    private String doctorName = "";
    private String specialty = "Médecin spécialiste en diabétologie";
    private String registrationNumber = "";
    private String address = "";
    private String phone = "";
    private String email = "";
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
