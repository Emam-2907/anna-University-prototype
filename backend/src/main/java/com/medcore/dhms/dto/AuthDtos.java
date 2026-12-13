package com.medcore.dhms.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;

public class AuthDtos {

    public record PatientRegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Pattern(regexp = "^[0-9+\\-() ]{8,20}$") String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotNull @Past LocalDate dateOfBirth,
            @NotBlank @Pattern(regexp = "MALE|FEMALE|OTHER") String gender,
            @NotBlank @Pattern(regexp = "A\\+|A-|B\\+|B-|AB\\+|AB-|O\\+|O-|UNKNOWN") String bloodGroup,
            @NotBlank @Size(min = 5, max = 500) String address,
            @NotBlank @Size(min = 2, max = 120) String emergencyContactName,
            @NotBlank @Pattern(regexp = "^[0-9+\\-() ]{8,20}$") String emergencyContactPhone,
            String allergies,
            String chronicConditions,
            @AssertTrue(message = "Privacy consent must be accepted") boolean privacyConsentAccepted,
            @Pattern(regexp = "en|ta|hi|te|ml|kn") String preferredLanguage
    ) {}

    public record DoctorRegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Pattern(regexp = "^[0-9+\\-() ]{8,20}$") String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 2, max = 120) String specialization,
            @NotBlank @Size(min = 2, max = 100) String department,
            @NotBlank @Size(min = 4, max = 64) String licenseNumber,
            @NotBlank @Size(min = 2, max = 150) String qualification,
            @NotNull @DecimalMin("0.00") BigDecimal consultationFee,
            boolean emergencyDuty,
            @Pattern(regexp = "en|ta|hi|te|ml|kn") String preferredLanguage
    ) {}

    public record NurseRegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Pattern(regexp = "^[0-9+\\-() ]{8,20}$") String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 2, max = 100) String department,
            @NotBlank @Size(min = 2, max = 80) String wardAssigned,
            @NotBlank @Size(min = 4, max = 64) String licenseNumber,
            @Pattern(regexp = "en|ta|hi|te|ml|kn") String preferredLanguage
    ) {}

    public record AdminRegisterRequest(
            @NotBlank @Size(min = 2, max = 120) String fullName,
            @NotBlank @Email @Size(max = 150) String email,
            @NotBlank @Pattern(regexp = "^[0-9+\\-() ]{8,20}$") String phone,
            @NotBlank @Size(min = 8, max = 72) String password,
            @Pattern(regexp = "en|ta|hi|te|ml|kn") String preferredLanguage
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password,
            @NotBlank @Pattern(regexp = "PATIENT|DOCTOR|NURSE|ADMIN") String portal,
            String totpCode
    ) {}

    public record MfaCodeRequest(
            @NotBlank @Pattern(regexp = "^\\d{6}$") String totpCode
    ) {}

    public record ForgotPasswordRequest(
            @NotBlank @Email String email
    ) {}

    public record ResetPasswordRequest(
            @NotBlank String resetToken,
            @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {}

    public record LanguagePreferenceRequest(
            @NotBlank @Pattern(regexp = "en|ta|hi|te|ml|kn") String language
    ) {}

    public record AuthResponse(
            String token,
            String role,
            Long userId,
            String fullName,
            String email,
            String preferredLanguage,
            String portalIdentifier,
            boolean mfaEnabled
    ) {}
}
