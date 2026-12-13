package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "nurse_assignments")
public class NurseAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "nurse_id", nullable = false)
    private Nurse nurse;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @Column(name = "care_schedule", nullable = false, length = 255)
    private String careSchedule;

    @Column(name = "doctor_instructions", columnDefinition = "TEXT")
    private String doctorInstructions;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt = Instant.now();

    public Long getId() { return id; }
    public Nurse getNurse() { return nurse; }
    public void setNurse(Nurse nurse) { this.nurse = nurse; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public String getCareSchedule() { return careSchedule; }
    public void setCareSchedule(String careSchedule) { this.careSchedule = careSchedule; }
    public String getDoctorInstructions() { return doctorInstructions; }
    public void setDoctorInstructions(String doctorInstructions) { this.doctorInstructions = doctorInstructions; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getAssignedAt() { return assignedAt; }
}
