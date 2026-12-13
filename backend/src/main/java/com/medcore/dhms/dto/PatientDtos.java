package com.medcore.dhms.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public class PatientDtos {

    public record BookAppointmentRequest(
            @NotNull Long doctorId,
            @NotNull @Future Instant scheduledAt,
            @NotBlank @Size(min = 3, max = 500) String reason,
            @Pattern(regexp = "NORMAL|FOLLOW_UP|URGENT") String priorityLevel
    ) {}

    public record UpdateConsentRequest(
            @NotNull Long doctorId,
            boolean granted,
            @Size(max = 255) String notes
    ) {}

    public record UpdateProfileRequest(
            @NotBlank @Size(min = 5, max = 500) String address,
            @NotBlank @Size(min = 2, max = 120) String emergencyContactName,
            @NotBlank @Pattern(regexp = "^[0-9+\\-() ]{8,20}$") String emergencyContactPhone,
            String allergies,
            String chronicConditions
    ) {}

    public record PatientProfileView(
            Long patientId,
            String patientUid,
            String fullName,
            String email,
            String phone,
            LocalDate dateOfBirth,
            String gender,
            String bloodGroup,
            String address,
            String emergencyContactName,
            String emergencyContactPhone,
            String allergies,
            String chronicConditions,
            String careStatus,
            boolean privacyConsentAccepted,
            DoctorSummaryView assignedDoctor
    ) {}

    public record DoctorSummaryView(
            Long doctorId,
            String doctorCode,
            String fullName,
            String specialization,
            String department,
            String qualification,
            BigDecimal consultationFee,
            String availabilityStatus,
            boolean emergencyDuty
    ) {}

    public record AppointmentView(
            Long id,
            String appointmentCode,
            Long patientId,
            String patientUid,
            String patientName,
            Long doctorId,
            String doctorName,
            String specialization,
            String department,
            Instant scheduledAt,
            String reason,
            String status,
            String priorityLevel,
            String clinicalNotes
    ) {}

    public record MedicalRecordView(
            Long id,
            String recordCode,
            Instant visitDate,
            String doctorName,
            String department,
            String chiefComplaint,
            String diagnosis,
            String treatmentPlan,
            String treatmentProgress,
            String vitalsSummary,
            boolean clinicalAttentionRequired
    ) {}

    public record PrescriptionItemView(
            Long medicineId,
            String medicineCode,
            String genericName,
            String brandName,
            String dosageForm,
            String strength,
            BigDecimal unitPrice,
            String safetyWarnings,
            String dosage,
            String frequency,
            int durationDays,
            int quantity,
            String notes
    ) {}

    public record PrescriptionView(
            Long id,
            String prescriptionCode,
            Instant prescribedAt,
            String doctorName,
            String specialization,
            String instructions,
            String status,
            List<PrescriptionItemView> items
    ) {}

    public record MedicalReportView(
            Long id,
            String reportCode,
            String testName,
            String testCategory,
            String doctorName,
            String recommendationNotes,
            String resultSummary,
            String abnormalityFlag,
            String status,
            Instant recommendedAt,
            Instant completedAt
    ) {}

    public record ConsentView(
            Long id,
            Long doctorId,
            String doctorName,
            String specialization,
            String scope,
            boolean granted,
            Instant grantedAt,
            Instant revokedAt,
            String notes
    ) {}

    public record NotificationView(
            Long id,
            String category,
            String severity,
            String title,
            String message,
            boolean read,
            Instant createdAt,
            String deliveryChannel,
            String deliveryStatus,
            String deliveryError
    ) {}
}
