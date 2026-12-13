package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "emergency_assignments")
public class EmergencyAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "emergency_case_id", nullable = false)
    private EmergencyCase emergencyCase;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "doctor_id")
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "bed_id")
    private HospitalBed bed;

    @Column(name = "ambulance_unit", length = 60)
    private String ambulanceUnit;

    @Column(name = "ambulance_eta_minutes")
    private Integer ambulanceEtaMinutes;

    @Column(name = "dispatch_status", nullable = false, length = 30)
    private String dispatchStatus = "DISPATCHED";

    @Column(name = "escalation_level", nullable = false, length = 30)
    private String escalationLevel = "L1_STANDARD";

    @Column(name = "response_notes", length = 500)
    private String responseNotes;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt = Instant.now();

    @Column(name = "arrived_at")
    private Instant arrivedAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    public void onUpdate() { this.updatedAt = Instant.now(); }

    public Long getId() { return id; }
    public EmergencyCase getEmergencyCase() { return emergencyCase; }
    public void setEmergencyCase(EmergencyCase emergencyCase) { this.emergencyCase = emergencyCase; }
    public Doctor getDoctor() { return doctor; }
    public void setDoctor(Doctor doctor) { this.doctor = doctor; }
    public HospitalBed getBed() { return bed; }
    public void setBed(HospitalBed bed) { this.bed = bed; }
    public String getAmbulanceUnit() { return ambulanceUnit; }
    public void setAmbulanceUnit(String ambulanceUnit) { this.ambulanceUnit = ambulanceUnit; }
    public Integer getAmbulanceEtaMinutes() { return ambulanceEtaMinutes; }
    public void setAmbulanceEtaMinutes(Integer ambulanceEtaMinutes) { this.ambulanceEtaMinutes = ambulanceEtaMinutes; }
    public String getDispatchStatus() { return dispatchStatus; }
    public void setDispatchStatus(String dispatchStatus) { this.dispatchStatus = dispatchStatus; }
    public String getEscalationLevel() { return escalationLevel; }
    public void setEscalationLevel(String escalationLevel) { this.escalationLevel = escalationLevel; }
    public String getResponseNotes() { return responseNotes; }
    public void setResponseNotes(String responseNotes) { this.responseNotes = responseNotes; }
    public Instant getAssignedAt() { return assignedAt; }
    public Instant getArrivedAt() { return arrivedAt; }
    public void setArrivedAt(Instant arrivedAt) { this.arrivedAt = arrivedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
