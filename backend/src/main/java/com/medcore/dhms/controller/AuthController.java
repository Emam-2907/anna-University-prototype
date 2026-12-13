package com.medcore.dhms.controller;

import com.medcore.dhms.dto.AuthDtos.*;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SecurityUtils securityUtils;

    public AuthController(AuthService authService, SecurityUtils securityUtils) {
        this.authService = authService;
        this.securityUtils = securityUtils;
    }

    @PostMapping("/register/patient")
    public ResponseEntity<AuthResponse> registerPatient(
            @Valid @RequestBody PatientRegisterRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                authService.registerPatient(request, SecurityUtils.extractClientIp(httpReq), httpReq.getHeader("User-Agent"))
        );
    }

    @PostMapping("/register/doctor")
    public ResponseEntity<AuthResponse> registerDoctor(
            @Valid @RequestBody DoctorRegisterRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                authService.registerDoctor(request, SecurityUtils.extractClientIp(httpReq), httpReq.getHeader("User-Agent"))
        );
    }

    @PostMapping("/register/nurse")
    public ResponseEntity<AuthResponse> registerNurse(
            @Valid @RequestBody NurseRegisterRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                authService.registerNurse(request, SecurityUtils.extractClientIp(httpReq), httpReq.getHeader("User-Agent"))
        );
    }

    @PostMapping("/register/admin")
    public ResponseEntity<AuthResponse> registerAdmin(
            @Valid @RequestBody AdminRegisterRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                authService.registerAdmin(request, SecurityUtils.extractClientIp(httpReq), httpReq.getHeader("User-Agent"))
        );
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(
                authService.login(request, SecurityUtils.extractClientIp(httpReq), httpReq.getHeader("User-Agent"))
        );
    }

    @PostMapping("/mfa/setup")
    public ResponseEntity<Map<String, Object>> setupMfa(HttpServletRequest httpReq) {
        User user = securityUtils.getCurrentUser();
        return ResponseEntity.ok(authService.setupMfa(user, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/mfa/enable")
    public ResponseEntity<Map<String, Object>> enableMfa(
            @Valid @RequestBody MfaCodeRequest request,
            HttpServletRequest httpReq) {
        User user = securityUtils.getCurrentUser();
        return ResponseEntity.ok(authService.enableMfa(user, request.totpCode(), SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/mfa/disable")
    public ResponseEntity<Map<String, Object>> disableMfa(
            @Valid @RequestBody MfaCodeRequest request,
            HttpServletRequest httpReq) {
        User user = securityUtils.getCurrentUser();
        return ResponseEntity.ok(authService.disableMfa(user, request.totpCode(), SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest httpReq) {
        User user = securityUtils.getCurrentUser();
        authService.logout(user, securityUtils.getCurrentTokenJti(), SecurityUtils.extractClientIp(httpReq));
        return ResponseEntity.ok(Map.of("status", "LOGGED_OUT"));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(authService.initiatePasswordReset(request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletRequest httpReq) {
        authService.resetPassword(request, SecurityUtils.extractClientIp(httpReq));
        return ResponseEntity.ok(Map.of("status", "PASSWORD_UPDATED"));
    }

    @PutMapping("/language")
    public ResponseEntity<Map<String, String>> updateLanguage(@Valid @RequestBody LanguagePreferenceRequest request) {
        User user = securityUtils.getCurrentUser();
        authService.updatePreferredLanguage(user, request.language());
        return ResponseEntity.ok(Map.of("preferredLanguage", request.language()));
    }

    @GetMapping("/me")
    public ResponseEntity<Map<String, Object>> me() {
        User user = securityUtils.getCurrentUser();
        return ResponseEntity.ok(Map.of(
                "userId", user.getId(),
                "fullName", user.getFullName(),
                "email", user.getEmail(),
                "role", user.getRole().getName(),
                "preferredLanguage", user.getPreferredLanguage(),
                "mfaEnabled", user.isMfaEnabled()
        ));
    }
}
