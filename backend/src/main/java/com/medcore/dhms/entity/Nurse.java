package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "nurses")
public class Nurse {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(name = "nurse_code", nullable = false, unique = true, length = 32)
    private String nurseCode;

    @Column(nullable = false, length = 100)
    private String department;

    @Column(name = "ward_assigned", nullable = false, length = 80)
    private String wardAssigned;

    @Column(name = "license_number", nullable = false, unique = true, length = 64)
    private String licenseNumber;

    @Column(name = "shift_status", nullable = false, length = 20)
    private String shiftStatus = "ON_DUTY";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getNurseCode() { return nurseCode; }
    public void setNurseCode(String nurseCode) { this.nurseCode = nurseCode; }
    public String getDepartment() { return department; }
    public void setDepartment(String department) { this.department = department; }
    public String getWardAssigned() { return wardAssigned; }
    public void setWardAssigned(String wardAssigned) { this.wardAssigned = wardAssigned; }
    public String getLicenseNumber() { return licenseNumber; }
    public void setLicenseNumber(String licenseNumber) { this.licenseNumber = licenseNumber; }
    public String getShiftStatus() { return shiftStatus; }
    public void setShiftStatus(String shiftStatus) { this.shiftStatus = shiftStatus; }
    public Instant getCreatedAt() { return createdAt; }
}
