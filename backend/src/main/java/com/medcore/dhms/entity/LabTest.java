package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "lab_tests")
public class LabTest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "test_code", nullable = false, unique = true, length = 32)
    private String testCode;

    @Column(name = "test_name", nullable = false, length = 180)
    private String testName;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(name = "sample_type", nullable = false, length = 60)
    private String sampleType;

    @Column(name = "standard_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal standardFee;

    @Column(name = "reference_range", nullable = false, length = 180)
    private String referenceRange;

    @Column(name = "turnaround_hours", nullable = false)
    private int turnaroundHours = 6;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public Long getId() { return id; }
    public String getTestCode() { return testCode; }
    public void setTestCode(String testCode) { this.testCode = testCode; }
    public String getTestName() { return testName; }
    public void setTestName(String testName) { this.testName = testName; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getSampleType() { return sampleType; }
    public void setSampleType(String sampleType) { this.sampleType = sampleType; }
    public BigDecimal getStandardFee() { return standardFee; }
    public void setStandardFee(BigDecimal standardFee) { this.standardFee = standardFee; }
    public String getReferenceRange() { return referenceRange; }
    public void setReferenceRange(String referenceRange) { this.referenceRange = referenceRange; }
    public int getTurnaroundHours() { return turnaroundHours; }
    public void setTurnaroundHours(int turnaroundHours) { this.turnaroundHours = turnaroundHours; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
