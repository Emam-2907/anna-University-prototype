package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "medication_administration")
public class MedicationAdministration {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "mar_code", nullable = false, unique = true, length = 32)
    private String marCode;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "nurse_id", nullable = false)
    private Nurse nurse;

    @Column(name = "prescription_id")
    private Long prescriptionId;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "medicine_id", nullable = false)
    private Medicine medicine;

    @Column(name = "dosage_given", nullable = false, length = 80)
    private String dosageGiven;

    @Column(nullable = false, length = 40)
    private String route = "ORAL";

    @Column(nullable = false, length = 20)
    private String status = "ADMINISTERED";

    @Column(name = "clinical_notes", length = 255)
    private String clinicalNotes;

    @Column(name = "administered_at", nullable = false, updatable = false)
    private Instant administeredAt = Instant.now();

    public Long getId() { return id; }
    public String getMarCode() { return marCode; }
    public void setMarCode(String marCode) { this.marCode = marCode; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public Nurse getNurse() { return nurse; }
    public void setNurse(Nurse nurse) { this.nurse = nurse; }
    public Long getPrescriptionId() { return prescriptionId; }
    public void setPrescriptionId(Long prescriptionId) { this.prescriptionId = prescriptionId; }
    public Medicine getMedicine() { return medicine; }
    public void setMedicine(Medicine medicine) { this.medicine = medicine; }
    public String getDosageGiven() { return dosageGiven; }
    public void setDosageGiven(String dosageGiven) { this.dosageGiven = dosageGiven; }
    public String getRoute() { return route; }
    public void setRoute(String route) { this.route = route; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getClinicalNotes() { return clinicalNotes; }
    public void setClinicalNotes(String clinicalNotes) { this.clinicalNotes = clinicalNotes; }
    public Instant getAdministeredAt() { return administeredAt; }
}
