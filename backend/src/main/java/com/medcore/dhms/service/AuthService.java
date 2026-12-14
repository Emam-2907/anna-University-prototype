package com.medcore.dhms.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.medcore.dhms.dto.AuthDtos.*;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.integration.SmtpEmailIntegrationService;
import com.medcore.dhms.repository.*;
import com.medcore.dhms.security.JwtService;
import com.medcore.dhms.security.TotpMfaService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.Year;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NurseRepository nurseRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final LoginSecurityEventRepository securityEventRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TotpMfaService totpMfaService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final SmtpEmailIntegrationService smtpService;
    private final int maxFailedAttempts;
    private final int lockoutMinutes;
    private final SecureRandom secureRandom = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            NurseRepository nurseRepository,
            UserSessionRepository sessionRepository,
            PasswordResetTokenRepository resetTokenRepository,
            LoginSecurityEventRepository securityEventRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            TotpMfaService totpMfaService,
            AuditLogService auditLogService,
            NotificationService notificationService,
            SmtpEmailIntegrationService smtpService,
            @Value("${dhms.security.max-failed-attempts:5}") int maxFailedAttempts,
            @Value("${dhms.security.lockout-minutes:15}") int lockoutMinutes) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.nurseRepository = nurseRepository;
        this.sessionRepository = sessionRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.securityEventRepository = securityEventRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.totpMfaService = totpMfaService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.smtpService = smtpService;
        this.maxFailedAttempts = maxFailedAttempts;
        this.lockoutMinutes = lockoutMinutes;
    }

    @Transactional
    public AuthResponse registerPatient(PatientRegisterRequest req, String ipAddress, String userAgent) {
        validateUniqueIdentity(req.email(), req.phone());
        Role role = requireRole("ROLE_PATIENT");

        User user = createBaseUser(role, req.email(), req.phone(), req.password(), req.fullName(), req.preferredLanguage(), ipAddress, userAgent);

        Patient patient = new Patient();
        patient.setUser(user);
        patient.setPatientUid("PAT-" + Year.now().getValue() + "-" + String.format("%05d", user.getId()));
        patient.setDateOfBirth(req.dateOfBirth());
        patient.setGender(req.gender());
        patient.setBloodGroup(req.bloodGroup());
        patient.setAddress(req.address().trim());
        patient.setEmergencyContactName(req.emergencyContactName().trim());
        patient.setEmergencyContactPhone(req.emergencyContactPhone().trim());
        patient.setAllergies(blankToNull(req.allergies()));
        patient.setChronicConditions(blankToNull(req.chronicConditions()));
        patient.setPrivacyConsentAccepted(req.privacyConsentAccepted());
        patient.setConsentUpdatedAt(Instant.now());
        patient = patientRepository.save(patient);

        notificationService.notifyUser(
                user, "ACCOUNT", "INFO",
                "Welcome to MedCore Digital Hospital",
                "Your Patient ID " + patient.getPatientUid() + " is active. Manage doctor consents anytime in Privacy Settings.",
                "PATIENT", patient.getId());

        auditLogService.record(user, "PATIENT_REGISTERED", "PATIENT", patient.getPatientUid(),
                "Patient registered with privacy consent accepted", ipAddress);

        return createSessionResponse(user, patient.getPatientUid(), ipAddress, userAgent);
    }

    @Transactional
    public AuthResponse registerDoctor(DoctorRegisterRequest req, String ipAddress, String userAgent) {
        validateUniqueIdentity(req.email(), req.phone());
        if (doctorRepository.existsByLicenseNumber(req.licenseNumber().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "ERR_DUPLICATE_LICENSE", "Medical license number is already registered");
        }
        Role role = requireRole("ROLE_DOCTOR");
        User user = createBaseUser(role, req.email(), req.phone(), req.password(), req.fullName(), req.preferredLanguage(), ipAddress, userAgent);

        Doctor doctor = new Doctor();
        doctor.setUser(user);
        doctor.setDoctorCode("DOC-" + Year.now().getValue() + "-" + String.format("%04d", user.getId()));
        doctor.setSpecialization(req.specialization().trim());
        doctor.setDepartment(req.department().trim());
        doctor.setLicenseNumber(req.licenseNumber().trim());
        doctor.setQualification(req.qualification().trim());
        doctor.setConsultationFee(req.consultationFee());
        doctor.setEmergencyDuty(req.emergencyDuty());
        doctor.setAvailabilityStatus("AVAILABLE");
        doctor = doctorRepository.save(doctor);

        notificationService.notifyUser(
                user, "ACCOUNT", "INFO",
                "Doctor Workstation Provisioned",
                "Doctor Code " + doctor.getDoctorCode() + " active in " + doctor.getDepartment() + ".",
                "DOCTOR", doctor.getId());

        auditLogService.record(user, "DOCTOR_REGISTERED", "DOCTOR", doctor.getDoctorCode(),
                "Doctor registered with license " + doctor.getLicenseNumber(), ipAddress);

        return createSessionResponse(user, doctor.getDoctorCode(), ipAddress, userAgent);
    }

    @Transactional
    public AuthResponse registerNurse(NurseRegisterRequest req, String ipAddress, String userAgent) {
        validateUniqueIdentity(req.email(), req.phone());
        if (nurseRepository.existsByLicenseNumber(req.licenseNumber().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "ERR_DUPLICATE_LICENSE", "Nursing license number is already registered");
        }
        Role role = requireRole("ROLE_NURSE");
        User user = createBaseUser(role, req.email(), req.phone(), req.password(), req.fullName(), req.preferredLanguage(), ipAddress, userAgent);

        Nurse nurse = new Nurse();
        nurse.setUser(user);
        nurse.setNurseCode("NRS-" + Year.now().getValue() + "-" + String.format("%04d", user.getId()));
        nurse.setDepartment(req.department().trim());
        nurse.setWardAssigned(req.wardAssigned().trim());
        nurse.setLicenseNumber(req.licenseNumber().trim());
        nurse.setShiftStatus("ON_DUTY");
        nurse = nurseRepository.save(nurse);

        notificationService.notifyUser(
                user, "ACCOUNT", "INFO",
                "Nurse Workstation Active",
                "Nurse Code " + nurse.getNurseCode() + " assigned to " + nurse.getWardAssigned() + ".",
                "NURSE", nurse.getId());

        auditLogService.record(user, "NURSE_REGISTERED", "NURSE", nurse.getNurseCode(),
                "Nurse registered with license " + nurse.getLicenseNumber(), ipAddress);

        return createSessionResponse(user, nurse.getNurseCode(), ipAddress, userAgent);
    }

    @Transactional
    public AuthResponse registerAdmin(AdminRegisterRequest req, String ipAddress, String userAgent) {
        validateUniqueIdentity(req.email(), req.phone());
        Role role = requireRole("ROLE_ADMIN");
        User user = createBaseUser(role, req.email(), req.phone(), req.password(), req.fullName(), req.preferredLanguage(), ipAddress, userAgent);

        String adminCode = "ADM-" + Year.now().getValue() + "-" + String.format("%04d", user.getId());
        auditLogService.record(user, "ADMIN_REGISTERED", "USER", adminCode,
                "Hospital Administrator registered", ipAddress);

        return createSessionResponse(user, adminCode, ipAddress, userAgent);
    }

    @Transactional
    public AuthResponse login(LoginRequest req, String ipAddress, String userAgent) {
        String email = req.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);

        if (user == null) {
            recordSecurityEvent(null, email, "UNKNOWN_EMAIL_LOGIN", ipAddress, userAgent, "MEDIUM", "Login attempted for unknown email");
            auditLogService.recordFailure(null, "ANONYMOUS", "LOGIN_FAILED", "USER", email, "Unknown email", ipAddress);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ERR_INVALID_CREDENTIALS", "Invalid email or password");
        }

        if (!user.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCOUNT_DISABLED", "Account is deactivated");
        }

        if (user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now())) {
            recordSecurityEvent(user.getId(), email, "LOCKED_ACCOUNT_ATTEMPT", ipAddress, userAgent, "HIGH", "Login attempted during lockout window");
            throw new ApiException(HttpStatus.LOCKED, "ERR_ACCOUNT_LOCKED", "Account temporarily locked due to repeated failed attempts");
        }

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            int attempts = user.getFailedLoginAttempts() + 1;
            user.setFailedLoginAttempts(attempts);
            if (attempts >= maxFailedAttempts) {
                user.setLockedUntil(Instant.now().plus(lockoutMinutes, ChronoUnit.MINUTES));
                recordSecurityEvent(user.getId(), email, "BRUTE_FORCE_LOCKOUT", ipAddress, userAgent, "CRITICAL",
                        "Account locked after " + attempts + " failed attempts");
                notificationService.notifyUser(user, "SECURITY", "CRITICAL",
                        "Account Temporarily Locked",
                        "Repeated failed login attempts detected from IP " + ipAddress + ".",
                        "USER", user.getId());
            } else {
                recordSecurityEvent(user.getId(), email, "FAILED_PASSWORD", ipAddress, userAgent, "MEDIUM",
                        "Invalid password attempt " + attempts);
            }
            userRepository.save(user);
            auditLogService.recordFailure(user.getId(), user.getRole().getName(), "LOGIN_FAILED", "USER",
                    String.valueOf(user.getId()), "Invalid password (attempt " + attempts + ")", ipAddress);
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ERR_INVALID_CREDENTIALS", "Invalid email or password");
        }

        String expectedRole = switch (req.portal()) {
            case "PATIENT" -> "ROLE_PATIENT";
            case "DOCTOR" -> "ROLE_DOCTOR";
            case "NURSE" -> "ROLE_NURSE";
            case "ADMIN" -> "ROLE_ADMIN";
            default -> "";
        };

        if (!user.getRole().getName().equals(expectedRole)) {
            recordSecurityEvent(user.getId(), email, "PORTAL_MISMATCH", ipAddress, userAgent, "HIGH",
                    "Role " + user.getRole().getName() + " attempted login via " + req.portal() + " portal");
            auditLogService.recordFailure(user.getId(), user.getRole().getName(), "PORTAL_MISMATCH", "USER",
                    String.valueOf(user.getId()), "Attempted login on " + req.portal() + " portal", ipAddress);
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_PORTAL_ROLE_MISMATCH",
                    "Account is not authorized for the " + req.portal() + " portal");
        }

        // Multi-Factor Authentication (TOTP RFC 6238) check when enabled
        if (user.isMfaEnabled()) {
            if (req.totpCode() == null || req.totpCode().isBlank()) {
                throw new ApiException(HttpStatus.UNAUTHORIZED, "ERR_MFA_REQUIRED", "Multi-factor 6-digit TOTP code required");
            }
            if (!totpMfaService.verifyCode(user.getMfaSecret(), req.totpCode().trim())) {
                recordSecurityEvent(user.getId(), email, "MFA_FAILED", ipAddress, userAgent, "HIGH", "Invalid TOTP verification code");
                throw new ApiException(HttpStatus.UNAUTHORIZED, "ERR_INVALID_MFA_CODE", "Invalid multi-factor verification code");
            }
        }

        // Suspicious login monitoring: detect new IP or new device fingerprint
        String safeUa = userAgent != null && userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent;
        if (user.getLastLoginIp() != null && !user.getLastLoginIp().equals(ipAddress)) {
            recordSecurityEvent(user.getId(), email, "NEW_IP_LOGIN", ipAddress, safeUa, "MEDIUM",
                    "Login from new IP " + ipAddress + " (previous: " + user.getLastLoginIp() + ")");
            notificationService.notifyUser(user, "SECURITY", "WARNING",
                    "New Sign-In Location Detected",
                    "Your account was signed into from IP " + ipAddress + ".",
                    "USER", user.getId());
        } else {
            recordSecurityEvent(user.getId(), email, "LOGIN_SUCCESS", ipAddress, safeUa, "LOW", "Authenticated cleanly via " + req.portal());
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(Instant.now());
        user.setLastLoginIp(ipAddress);
        user.setLastUserAgent(safeUa);
        userRepository.save(user);

        String identifier = resolveIdentifier(user);
        auditLogService.record(user, "LOGIN_SUCCESS", "USER", String.valueOf(user.getId()),
                "Authenticated via " + req.portal() + " portal", ipAddress);

        return createSessionResponse(user, identifier, ipAddress, userAgent);
    }

    @Transactional
    public Map<String, Object> setupMfa(User user, String ipAddress) {
        String secret = totpMfaService.generateSecret();
        user.setMfaSecret(secret);
        userRepository.save(user);
        auditLogService.record(user, "MFA_SECRET_GENERATED", "USER", String.valueOf(user.getId()),
                "Generated TOTP MFA provisioning secret", ipAddress);
        String uri = totpMfaService.buildProvisioningUri(user.getEmail(), secret);
        return Map.of(
                "secret", secret,
                "provisioningUri", uri,
                "qrDataUri", buildQrSvgDataUri(uri),
                "mfaEnabled", user.isMfaEnabled()
        );
    }

    private String buildQrSvgDataUri(String content) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, 168, 168,
                    Map.of(EncodeHintType.MARGIN, 1));
            int w = matrix.getWidth();
            int h = matrix.getHeight();
            StringBuilder path = new StringBuilder();
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (matrix.get(x, y)) {
                        path.append("M").append(x).append(",").append(y).append("h1v1h-1z");
                    }
                }
            }
            String svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 " + w + " " + h
                    + "\" width=\"168\" height=\"168\" shape-rendering=\"crispEdges\">"
                    + "<rect width=\"100%\" height=\"100%\" fill=\"#ffffff\"/>"
                    + "<path d=\"" + path + "\" fill=\"#0f172a\"/></svg>";
            return "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return "";
        }
    }

    @Transactional
    public Map<String, Object> enableMfa(User user, String totpCode, String ipAddress) {
        if (user.getMfaSecret() == null || !totpMfaService.verifyCode(user.getMfaSecret(), totpCode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_INVALID_MFA_CODE", "Invalid 6-digit TOTP code");
        }
        user.setMfaEnabled(true);
        userRepository.save(user);
        auditLogService.record(user, "MFA_ENABLED", "USER", String.valueOf(user.getId()), "TOTP MFA enabled", ipAddress);
        return Map.of("mfaEnabled", true);
    }

    @Transactional
    public Map<String, Object> disableMfa(User user, String totpCode, String ipAddress) {
        if (user.isMfaEnabled() && !totpMfaService.verifyCode(user.getMfaSecret(), totpCode)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_INVALID_MFA_CODE", "Valid TOTP code required to disable MFA");
        }
        user.setMfaEnabled(false);
        user.setMfaSecret(null);
        userRepository.save(user);
        auditLogService.record(user, "MFA_DISABLED", "USER", String.valueOf(user.getId()), "TOTP MFA disabled", ipAddress);
        return Map.of("mfaEnabled", false);
    }

    @Transactional
    public void logout(User user, String tokenJti, String ipAddress) {
        if (tokenJti != null) {
            sessionRepository.findByTokenJti(tokenJti).ifPresent(session -> {
                session.setRevoked(true);
                sessionRepository.save(session);
            });
        }
        auditLogService.record(user, "LOGOUT", "USER", String.valueOf(user.getId()), "Session revoked on logout", ipAddress);
    }

    @Transactional
    public Map<String, Object> initiatePasswordReset(ForgotPasswordRequest req, String ipAddress) {
        String email = req.email().trim().toLowerCase();
        User user = userRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null) {
            return Map.of("status", "ACCEPTED", "delivery", "NONE", "messageKey", "MSG_RESET_IF_EXISTS");
        }

        byte[] raw = new byte[24];
        secureRandom.nextBytes(raw);
        String plainToken = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        String tokenHash = sha256Hex(plainToken);

        PasswordResetToken prt = new PasswordResetToken();
        prt.setUser(user);
        prt.setTokenHash(tokenHash);
        prt.setExpiresAt(Instant.now().plus(15, ChronoUnit.MINUTES));
        resetTokenRepository.save(prt);

        boolean emailed = smtpService.sendEmailIfConfigured(
                user.getEmail(),
                "MedCore DHMS - Password Reset Token",
                "Use this single-use reset token within 15 minutes: " + plainToken
        );

        auditLogService.record(user, "PASSWORD_RESET_REQUESTED", "USER", String.valueOf(user.getId()),
                "Password reset token issued; emailDispatched=" + emailed, ipAddress);

        if (emailed) {
            return Map.of("status", "SENT", "delivery", "EMAIL", "messageKey", "MSG_RESET_EMAIL_SENT");
        }
        return Map.of(
                "status", "LOCAL_TOKEN_ISSUED",
                "delivery", "LOCAL_PREVIEW_SMTP_UNCONFIGURED",
                "resetToken", plainToken,
                "expiresInMinutes", 15,
                "messageKey", "MSG_RESET_LOCAL_TOKEN"
        );
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req, String ipAddress) {
        String tokenHash = sha256Hex(req.resetToken().trim());
        PasswordResetToken prt = resetTokenRepository.findByTokenHash(tokenHash)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ERR_INVALID_RESET_TOKEN", "Invalid password reset token"));

        if (prt.isUsed() || prt.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_EXPIRED_RESET_TOKEN", "Reset token has expired or already been used");
        }

        User user = prt.getUser();
        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        userRepository.save(user);

        prt.setUsed(true);
        resetTokenRepository.save(prt);

        auditLogService.record(user, "PASSWORD_RESET_COMPLETED", "USER", String.valueOf(user.getId()),
                "Password changed via reset token", ipAddress);
    }

    @Transactional
    public void updatePreferredLanguage(User user, String language) {
        user.setPreferredLanguage(language);
        userRepository.save(user);
    }

    private Role requireRole(String roleName) {
        return roleRepository.findByName(roleName)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ERR_ROLE_MISSING", "Role missing: " + roleName));
    }

    private User createBaseUser(Role role, String email, String phone, String password, String fullName, String lang, String ip, String ua) {
        User user = new User();
        user.setRole(role);
        user.setEmail(email.trim().toLowerCase());
        user.setPhone(phone.trim());
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setFullName(fullName.trim());
        user.setPreferredLanguage(lang != null ? lang : "en");
        user.setLastLoginAt(Instant.now());
        user.setLastLoginIp(ip);
        user.setLastUserAgent(ua != null && ua.length() > 255 ? ua.substring(0, 255) : ua);
        return userRepository.save(user);
    }

    private String resolveIdentifier(User user) {
        return switch (user.getRole().getName()) {
            case "ROLE_PATIENT" -> patientRepository.findByUserId(user.getId()).map(Patient::getPatientUid).orElse("");
            case "ROLE_DOCTOR" -> doctorRepository.findByUserId(user.getId()).map(Doctor::getDoctorCode).orElse("");
            case "ROLE_NURSE" -> nurseRepository.findByUserId(user.getId()).map(Nurse::getNurseCode).orElse("");
            default -> "ADM-" + user.getId();
        };
    }

    private void recordSecurityEvent(Long userId, String email, String type, String ip, String ua, String risk, String details) {
        LoginSecurityEvent ev = new LoginSecurityEvent();
        ev.setUserId(userId);
        ev.setEmail(email);
        ev.setEventType(type);
        ev.setIpAddress(ip);
        ev.setUserAgent(ua != null && ua.length() > 255 ? ua.substring(0, 255) : ua);
        ev.setRiskLevel(risk);
        ev.setDetails(details);
        securityEventRepository.save(ev);
    }

    private AuthResponse createSessionResponse(User user, String identifier, String ipAddress, String userAgent) {
        JwtService.GeneratedToken generated = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole().getName());
        UserSession session = new UserSession();
        session.setUser(user);
        session.setTokenJti(generated.jti());
        session.setIpAddress(ipAddress);
        session.setUserAgent(userAgent != null && userAgent.length() > 255 ? userAgent.substring(0, 255) : userAgent);
        session.setExpiresAt(generated.expiresAt());
        sessionRepository.save(session);

        return new AuthResponse(
                generated.token(),
                user.getRole().getName(),
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPreferredLanguage(),
                identifier,
                user.isMfaEnabled()
        );
    }

    private void validateUniqueIdentity(String email, String phone) {
        if (userRepository.existsByEmailIgnoreCase(email.trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "ERR_EMAIL_EXISTS", "Email address is already registered");
        }
        if (userRepository.existsByPhone(phone.trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "ERR_PHONE_EXISTS", "Phone number is already registered");
        }
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }

    private String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
