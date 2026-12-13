package com.medcore.dhms.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;

public class DoctorDtos {

    public record CreateConsultationRequest(
            @NotNull Long patientId,
            Long appointmentId,
            @NotBlank @Size(min = 3, max = 300) String chiefComplaint,
            @NotBlank @Size(min = 3, max = 500) String diagnosis,
            @NotBlank @Size(min = 3, max = 2000) String treatmentPlan,
            @NotBlank @Pattern(regexp = "ACTIVE|IMPROVING|MONITORING|CRITICAL|COMPLETED") String treatmentProgress,
            @Size(max = 255) String vitalsSummary,
            boolean clinicalAttentionRequired
    ) {}

    public record PrescriptionLineRequest(
            @NotNull Long medicineId,
            @NotBlank @Size(max = 80) String dosage,
            @NotBlank @Size(max = 80) String frequency,
            @Min(1) @Max(365) int durationDays,
            @Min(1) @Max(500) int quantity,
            @Size(max = 255) String notes
    ) {}

    public record CreatePrescriptionRequest(
            @NotNull Long patientId,
            Long medicalRecordId,
            @Size(max = 1000) String instructions,
            @NotEmpty @Valid List<PrescriptionLineRequest> items
    ) {}

    public record RecommendTestRequest(
            @NotNull Long patientId,
            Long medicalRecordId,
            @NotBlank @Size(min = 2, max = 180) String testName,
            @NotBlank @Size(min = 2, max = 80) String testCategory,
            @Size(max = 500) String recommendationNotes
    ) {}

    public record UpdateReportResultRequest(
            @NotBlank @Size(min = 2, max = 2000) String resultSummary,
            @NotBlank @Pattern(regexp = "PENDING|NORMAL|ABNORMAL|CRITICAL") String abnormalityFlag,
            @NotBlank @Pattern(regexp = "RECOMMENDED|SAMPLE_COLLECTED|IN_LAB|COMPLETED") String status
    ) {}

    public record UpdatePatientStatusRequest(
            @NotBlank @Pattern(regexp = "STABLE|OBSERVATION|CRITICAL|DISCHARGED") String careStatus,
            String notes
    ) {}

    public record UpdateDoctorAvailabilityRequest(
            @NotBlank @Pattern(regexp = "AVAILABLE|IN_CONSULTATION|ON_EMERGENCY|OFF_DUTY") String availabilityStatus,
            boolean emergencyDuty
    ) {}

    public record UpdateAppointmentStatusRequest(
            @NotBlank @Pattern(regexp = "SCHEDULED|CHECKED_IN|IN_PROGRESS|COMPLETED|CANCELLED") String status,
            @Size(max = 2000) String clinicalNotes
    ) {}

    public record AssignedPatientView(
            Long patientId,
            String patientUid,
            String fullName,
            String gender,
            String bloodGroup,
            String careStatus,
            String allergies,
            String chronicConditions,
            boolean attentionRequired,
            boolean consentGranted,
            Instant lastVisitDate
    ) {}
}
