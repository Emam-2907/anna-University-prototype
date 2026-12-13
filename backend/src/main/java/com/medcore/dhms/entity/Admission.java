package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "admissions")
public class Admission {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admission_code", nullable = false, unique = true, length = 32)
    private String admissionCode;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "admitting_doctor_id", nullable = false)
    private Doctor admittingDoctor;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "bed_id", nullable = false)
    private HospitalBed bed;

    @Column(name = "admission_type", nullable = false, length = 30)
    private String admissionType = "PLANNED";

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(nullable = false, length = 20)
    private String status = "ADMITTED";

    @Column(name = "admitted_at", nullable = false, updatable = false)
    private Instant admittedAt = Instant.now();

    @Column(name = "discharged_at")
    private Instant dischargedAt;

    public Long getId() { return id; }
    public String getAdmissionCode() { return admissionCode; }
    public void setAdmissionCode(String admissionCode) { this.admissionCode = admissionCode; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public Doctor getAdmittingDoctor() { return admittingDoctor; }
    public void setAdmittingDoctor(Doctor admittingDoctor) { this.admittingDoctor = admittingDoctor; }
    public HospitalBed getBed() { return bed; }
    public void setBed(HospitalBed bed) { this.bed = bed; }
    public String getAdmissionType() { return admissionType; }
    public void setAdmissionType(String admissionType) { this.admissionType = admissionType; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getAdmittedAt() { return admittedAt; }
    public Instant getDischargedAt() { return dischargedAt; }
    public void setDischargedAt(Instant dischargedAt) { this.dischargedAt = dischargedAt; }
}
