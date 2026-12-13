package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "discharges")
public class Discharge {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "discharge_code", nullable = false, unique = true, length = 32)
    private String dischargeCode;

    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "admission_id", nullable = false, unique = true)
    private Admission admission;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "discharged_by_doctor_id", nullable = false)
    private Doctor dischargedByDoctor;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "bed_id", nullable = false)
    private HospitalBed bed;

    @Column(name = "discharge_summary", nullable = false, columnDefinition = "TEXT")
    private String dischargeSummary;

    @Column(name = "follow_up_instructions", columnDefinition = "TEXT")
    private String followUpInstructions;

    @Column(name = "room_days", nullable = false)
    private int roomDays = 1;

    @Column(name = "room_total_charge", nullable = false, precision = 12, scale = 2)
    private BigDecimal roomTotalCharge = BigDecimal.ZERO;

    @Column(name = "discharged_at", nullable = false)
    private Instant dischargedAt = Instant.now();

    public Long getId() { return id; }
    public String getDischargeCode() { return dischargeCode; }
    public void setDischargeCode(String dischargeCode) { this.dischargeCode = dischargeCode; }
    public Admission getAdmission() { return admission; }
    public void setAdmission(Admission admission) { this.admission = admission; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public Doctor getDischargedByDoctor() { return dischargedByDoctor; }
    public void setDischargedByDoctor(Doctor dischargedByDoctor) { this.dischargedByDoctor = dischargedByDoctor; }
    public HospitalBed getBed() { return bed; }
    public void setBed(HospitalBed bed) { this.bed = bed; }
    public String getDischargeSummary() { return dischargeSummary; }
    public void setDischargeSummary(String dischargeSummary) { this.dischargeSummary = dischargeSummary; }
    public String getFollowUpInstructions() { return followUpInstructions; }
    public void setFollowUpInstructions(String followUpInstructions) { this.followUpInstructions = followUpInstructions; }
    public int getRoomDays() { return roomDays; }
    public void setRoomDays(int roomDays) { this.roomDays = roomDays; }
    public BigDecimal getRoomTotalCharge() { return roomTotalCharge; }
    public void setRoomTotalCharge(BigDecimal roomTotalCharge) { this.roomTotalCharge = roomTotalCharge; }
    public Instant getDischargedAt() { return dischargedAt; }
}
