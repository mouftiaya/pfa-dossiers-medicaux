package ma.clinic.consultation.model;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** A test selected by the doctor in a laboratory request. */
@Entity
@Table(name = "lab_request_items", uniqueConstraints = @UniqueConstraint(columnNames = {"lab_request_id", "test_id"}))
public class LabRequestItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lab_request_id", nullable = false)
    private LabRequest labRequest;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "test_id", nullable = false)
    private LaboratoryTest test;

    public Long getId() { return id; }
    public LabRequest getLabRequest() { return labRequest; }
    public void setLabRequest(LabRequest labRequest) { this.labRequest = labRequest; }
    public LaboratoryTest getTest() { return test; }
    public void setTest(LaboratoryTest test) { this.test = test; }
}
