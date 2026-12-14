package com.medcore.dhms.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public class Phase2Dtos {

    // 1. Health Monitoring
    public record RecordVitalsRequest(
            @NotNull Long patientId,
            @Min(20) @Max(260) int heartRate,
            @Min(40) @Max(280) int systolicBp,
            @Min(20) @Max(180) int diastolicBp,
            @Min(40) @Max(100) int spo2,
            @NotNull @DecimalMin("30.0") @DecimalMax("45.0") BigDecimal temperatureC,
            @Min(5) @Max(60) Integer respiratoryRate,
            @Size(max = 500) String notes
    ) {}

    public record DeviceVitalsIngestRequest(
            @NotBlank String patientUid,
            @NotBlank String deviceIdentifier,
            @Min(20) @Max(260) int heartRate,
            @Min(40) @Max(280) int systolicBp,
            @Min(20) @Max(180) int diastolicBp,
            @Min(40) @Max(100) int spo2,
            @NotNull @DecimalMin("30.0") @DecimalMax("45.0") BigDecimal temperatureC,
            Integer respiratoryRate,
            String notes
    ) {}

    // 2. AI Clinical Support
    public record AiAnalyzeRequest(
            @NotNull Long patientId,
            @NotBlank @Pattern(regexp = "REPORT_SUMMARY|HISTORY_SUMMARY|MEDICATION_CONFLICT|RISK_ANALYSIS|TREND_ANALYSIS") String analysisType
    ) {}

    public record AiReviewRequest(
            @NotBlank @Pattern(regexp = "APPROVED_BY_DOCTOR|DISMISSED") String approvalStatus,
            @Size(max = 500) String doctorNotes
    ) {}

    // 3. Emergency Dispatch Upgrade
    public record EmergencyDispatchRequest(
            @NotNull Long emergencyCaseId,
            Long doctorId,
            Long bedId,
            @Size(max = 60) String ambulanceUnit,
            @Min(0) @Max(240) Integer ambulanceEtaMinutes,
            @NotBlank @Pattern(regexp = "DISPATCHED|EN_ROUTE|ON_SCENE|ARRIVED_ER|HANDOFF_COMPLETE") String dispatchStatus,
            @NotBlank @Pattern(regexp = "L1_STANDARD|L2_URGENT|L3_CRITICAL_ESCALATION") String escalationLevel,
            @Size(max = 500) String responseNotes
    ) {}

    // 4. Bed Management
    public record AdmitPatientRequest(
            @NotNull Long patientId,
            @NotNull Long bedId,
            Long admittingDoctorId,
            @NotBlank @Pattern(regexp = "PLANNED|EMERGENCY|ICU_TRANSFER") String admissionType,
            @NotBlank @Size(min = 3, max = 500) String reason
    ) {}

    public record DischargePatientRequest(
            @NotBlank @Size(min = 3, max = 2000) String dischargeSummary,
            @Size(max = 2000) String followUpInstructions,
            @Min(1) @Max(365) Integer roomDaysOverride
    ) {}

    // 5. Laboratory Management
    public record BookLabTestRequest(
            @NotNull Long patientId,
            @NotNull Long labTestId,
            Long doctorId,
            Long medicalRecordId
    ) {}

    public record UpdateLabStatusRequest(
            @NotBlank @Pattern(regexp = "SAMPLE_COLLECTED|PROCESSING") String status,
            @Size(max = 40) String sampleBarcode
    ) {}

    public record LabDoctorReviewRequest(
            @NotBlank @Pattern(regexp = "PENDING|NORMAL|ABNORMAL|CRITICAL") String abnormalityFlag,
            @Size(max = 500) String doctorReviewNotes
    ) {}

    // 6. Pharmacy Management
    public record RestockInventoryRequest(
            @NotNull Long medicineId,
            @NotBlank @Size(min = 2, max = 80) String category,
            @NotBlank @Size(min = 2, max = 64) String batchNumber,
            @Min(1) @Max(100000) int quantity,
            @Min(1) @Max(10000) int reorderLevel,
            @NotNull @Future LocalDate expiryDate,
            @NotBlank @Size(min = 2, max = 120) String supplierName
    ) {}

    public record DispensePrescriptionRequest(
            @NotNull Long prescriptionId,
            @Size(max = 255) String notes
    ) {}

    // 7. Nurse Management
    public record AssignNurseRequest(
            @NotNull Long nurseId,
            @NotNull Long patientId,
            @NotBlank @Size(min = 2, max = 255) String careSchedule,
            @Size(max = 2000) String doctorInstructions
    ) {}

    public record RecordMarRequest(
            @NotNull Long patientId,
            Long prescriptionId,
            @NotNull Long medicineId,
            @NotBlank @Size(min = 1, max = 80) String dosageGiven,
            @NotBlank @Pattern(regexp = "ORAL|IV|IM|SC|TOPICAL|INHALATION") String route,
            @NotBlank @Pattern(regexp = "ADMINISTERED|HELD|REFUSED") String status,
            @Size(max = 255) String clinicalNotes
    ) {}

    public record NurseConditionUpdateRequest(
            @NotBlank @Pattern(regexp = "STABLE|OBSERVATION|CRITICAL|DISCHARGED") String careStatus,
            @NotBlank @Size(min = 2, max = 500) String notes
    ) {}

    public record NurseShiftRequest(
            @NotBlank @Pattern(regexp = "ON_DUTY|BREAK|OFF_DUTY") String shiftStatus
    ) {}

    // 8. Telemedicine
    public record CreateTelemedicineRequest(
            Long doctorId,
            Long patientId,
            Long appointmentId,
            @NotNull Instant scheduledAt
    ) {}

    public record WebRtcSignalRequest(
            String offerSdp,
            String answerSdp,
            String iceCandidatesJson,
            @Pattern(regexp = "SCHEDULED|WAITING_ROOM|IN_CALL|COMPLETED|CANCELLED") String status
    ) {}

    public record CompleteTelemedicineRequest(
            @NotBlank @Size(min = 3, max = 2000) String consultationNotes,
            Instant followUpAt
    ) {}
}
