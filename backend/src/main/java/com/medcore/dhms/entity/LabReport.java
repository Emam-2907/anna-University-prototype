package com.medcore.dhms.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "lab_reports")
public class LabReport {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "lab_report_code", nullable = false, unique = true, length = 32)
    private String labReportCode;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "lab_test_id", nullable = false)
    private LabTest labTest;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "medical_record_id")
    private MedicalRecord medicalRecord;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "medical_report_id")
    private MedicalReport medicalReport;

    @Column(nullable = false, length = 30)
    private String status = "REQUESTED";

    @Column(name = "sample_barcode", length = 40)
    private String sampleBarcode;

    @Column(name = "result_summary", columnDefinition = "TEXT")
    private String resultSummary;

    @Column(name = "abnormality_flag", nullable = false, length = 20)
    private String abnormalityFlag = "PENDING";

    @Column(name = "document_filename", length = 255)
    private String documentFilename;

    @JsonIgnore
    @Column(name = "document_storage_path", length = 500)
    private String documentStoragePath;

    @Column(name = "document_mime_type", length = 100)
    private String documentMimeType;

    @Lob
    @JsonIgnore
    @Column(name = "document_content", columnDefinition = "LONGBLOB")
    private byte[] documentContent;

    @Column(name = "doctor_review_notes", length = 500)
    private String doctorReviewNotes;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt = Instant.now();

    @Column(name = "collected_at")
    private Instant collectedAt;

    @Column(name = "uploaded_at")
    private Instant uploadedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    public Long getId() { return id; }
    public String getLabReportCode() { return labReportCode; }
    public void setLabReportCode(String labReportCode) { this.labReportCode = labReportCode; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public Doctor getDoctor() { return doctor; }
    public void setDoctor(Doctor doctor) { this.doctor = doctor; }
    public LabTest getLabTest() { return labTest; }
    public void setLabTest(LabTest labTest) { this.labTest = labTest; }
    public MedicalRecord getMedicalRecord() { return medicalRecord; }
    public void setMedicalRecord(MedicalRecord medicalRecord) { this.medicalRecord = medicalRecord; }
    public MedicalReport getMedicalReport() { return medicalReport; }
    public void setMedicalReport(MedicalReport medicalReport) { this.medicalReport = medicalReport; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getSampleBarcode() { return sampleBarcode; }
    public void setSampleBarcode(String sampleBarcode) { this.sampleBarcode = sampleBarcode; }
    public String getResultSummary() { return resultSummary; }
    public void setResultSummary(String resultSummary) { this.resultSummary = resultSummary; }
    public String getAbnormalityFlag() { return abnormalityFlag; }
    public void setAbnormalityFlag(String abnormalityFlag) { this.abnormalityFlag = abnormalityFlag; }
    public String getDocumentFilename() { return documentFilename; }
    public void setDocumentFilename(String documentFilename) { this.documentFilename = documentFilename; }
    public String getDocumentStoragePath() { return documentStoragePath; }
    public void setDocumentStoragePath(String documentStoragePath) { this.documentStoragePath = documentStoragePath; }
    public String getDocumentMimeType() { return documentMimeType; }
    public void setDocumentMimeType(String documentMimeType) { this.documentMimeType = documentMimeType; }
    public byte[] getDocumentContent() { return documentContent; }
    public void setDocumentContent(byte[] documentContent) { this.documentContent = documentContent; }
    public String getDoctorReviewNotes() { return doctorReviewNotes; }
    public void setDoctorReviewNotes(String doctorReviewNotes) { this.doctorReviewNotes = doctorReviewNotes; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getCollectedAt() { return collectedAt; }
    public void setCollectedAt(Instant collectedAt) { this.collectedAt = collectedAt; }
    public Instant getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(Instant uploadedAt) { this.uploadedAt = uploadedAt; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
}
