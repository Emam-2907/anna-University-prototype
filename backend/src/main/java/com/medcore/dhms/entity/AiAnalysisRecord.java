package com.medcore.dhms.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "ai_analysis_records")
public class AiAnalysisRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "requested_by_doctor_id", nullable = false)
    private Doctor requestedByDoctor;

    @Column(name = "analysis_type", nullable = false, length = 40)
    private String analysisType;

    @Column(name = "input_summary", nullable = false, columnDefinition = "TEXT")
    private String inputSummary;

    @Column(name = "ai_suggestion", nullable = false, columnDefinition = "TEXT")
    private String aiSuggestion;

    @Column(name = "risk_level", nullable = false, length = 20)
    private String riskLevel = "LOW";

    @Column(name = "engine_source", nullable = false, length = 40)
    private String engineSource;

    @Column(name = "advisory_only", nullable = false)
    private boolean advisoryOnly = true;

    @Column(name = "approval_status", nullable = false, length = 30)
    private String approvalStatus = "PENDING_DOCTOR_REVIEW";

    @Column(name = "reviewed_by_doctor_id")
    private Long reviewedByDoctorId;

    @Column(name = "doctor_notes", length = 500)
    private String doctorNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    public Long getId() { return id; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public Doctor getRequestedByDoctor() { return requestedByDoctor; }
    public void setRequestedByDoctor(Doctor requestedByDoctor) { this.requestedByDoctor = requestedByDoctor; }
    public String getAnalysisType() { return analysisType; }
    public void setAnalysisType(String analysisType) { this.analysisType = analysisType; }
    public String getInputSummary() { return inputSummary; }
    public void setInputSummary(String inputSummary) { this.inputSummary = inputSummary; }
    public String getAiSuggestion() { return aiSuggestion; }
    public void setAiSuggestion(String aiSuggestion) { this.aiSuggestion = aiSuggestion; }
    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }
    public String getEngineSource() { return engineSource; }
    public void setEngineSource(String engineSource) { this.engineSource = engineSource; }
    public boolean isAdvisoryOnly() { return advisoryOnly; }
    public void setAdvisoryOnly(boolean advisoryOnly) { this.advisoryOnly = advisoryOnly; }
    public String getApprovalStatus() { return approvalStatus; }
    public void setApprovalStatus(String approvalStatus) { this.approvalStatus = approvalStatus; }
    public Long getReviewedByDoctorId() { return reviewedByDoctorId; }
    public void setReviewedByDoctorId(Long reviewedByDoctorId) { this.reviewedByDoctorId = reviewedByDoctorId; }
    public String getDoctorNotes() { return doctorNotes; }
    public void setDoctorNotes(String doctorNotes) { this.doctorNotes = doctorNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
}
