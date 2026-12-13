package com.medcore.dhms.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;

public class EmergencyDtos {

    public record RegisterEmergencyRequest(
            Long patientId,
            @NotBlank @Size(min = 2, max = 120) String patientName,
            @NotBlank @Pattern(regexp = "^[0-9+\\-() ]{8,20}$") String contactPhone,
            @Min(0) @Max(130) int age,
            @Pattern(regexp = "A\\+|A-|B\\+|B-|AB\\+|AB-|O\\+|O-|UNKNOWN") String bloodGroup,
            @NotBlank @Size(min = 3, max = 2000) String symptoms,
            @Min(20) @Max(260) Integer heartRate,
            @Min(40) @Max(280) Integer systolicBp,
            @Min(40) @Max(100) Integer spo2,
            @DecimalMin("30.0") @DecimalMax("45.0") BigDecimal temperatureC,
            @NotBlank @Pattern(regexp = "ALERT|VERBAL|PAIN|UNRESPONSIVE") String consciousnessLevel,
            boolean chestPain,
            boolean severeBleeding,
            boolean respiratoryDistress,
            Long preferredDoctorId
    ) {}

    public record AssignEmergencyDoctorRequest(
            @NotNull Long doctorId
    ) {}

    public record UpdateEmergencyCaseRequest(
            @NotBlank @Pattern(regexp = "REGISTERED|TRIAGED|IN_TREATMENT|STABILIZED|TRANSFERRED|DISCHARGED") String status,
            @Pattern(regexp = "CRITICAL|HIGH|MODERATE|LOW") String clinicianOverrideSeverity
    ) {}

    public record EmergencyCaseView(
            Long id,
            String caseCode,
            Long patientId,
            String patientName,
            String contactPhone,
            int age,
            String bloodGroup,
            String symptoms,
            Integer heartRate,
            Integer systolicBp,
            Integer spo2,
            BigDecimal temperatureC,
            String consciousnessLevel,
            int priorityScore,
            String severityLevel,
            String priorityEngineSource,
            String clinicianOverrideSeverity,
            Long assignedDoctorId,
            String assignedDoctorName,
            String status,
            Instant registeredAt
    ) {}
}
