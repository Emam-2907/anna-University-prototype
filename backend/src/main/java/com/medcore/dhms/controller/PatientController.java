package com.medcore.dhms.controller;

import com.medcore.dhms.dto.PatientDtos.*;
import com.medcore.dhms.entity.Patient;
import com.medcore.dhms.repository.AuditLogRepository;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.BillingService;
import com.medcore.dhms.service.NotificationService;
import com.medcore.dhms.service.PatientService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/patient")
public class PatientController {

    private final SecurityUtils securityUtils;
    private final PatientService patientService;
    private final BillingService billingService;
    private final NotificationService notificationService;
    private final AuditLogRepository auditLogRepository;

    public PatientController(
            SecurityUtils securityUtils,
            PatientService patientService,
            BillingService billingService,
            NotificationService notificationService,
            AuditLogRepository auditLogRepository) {
        this.securityUtils = securityUtils;
        this.patientService = patientService;
        this.billingService = billingService;
        this.notificationService = notificationService;
        this.auditLogRepository = auditLogRepository;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> getDashboard() {
        Patient patient = securityUtils.getCurrentPatient();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("profile", patientService.getProfile(patient));
        data.put("appointments", patientService.getAppointments(patient));
        data.put("medicalHistory", patientService.getMedicalHistory(patient));
        data.put("prescriptions", patientService.getPrescriptions(patient));
        data.put("reports", patientService.getMedicalReports(patient));
        data.put("bills", billingService.getPatientBills(patient.getId()));
        data.put("payments", billingService.getPatientPayments(patient.getId()));
        data.put("consents", patientService.getConsents(patient));
        data.put("notifications", notificationService.getForUser(patient.getUser().getId()));
        return ResponseEntity.ok(data);
    }

    @PutMapping("/profile")
    public ResponseEntity<PatientProfileView> updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            HttpServletRequest httpReq) {
        Patient patient = securityUtils.getCurrentPatient();
        return ResponseEntity.ok(patientService.updateProfile(patient, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/appointments")
    public ResponseEntity<AppointmentView> bookAppointment(
            @Valid @RequestBody BookAppointmentRequest request,
            HttpServletRequest httpReq) {
        Patient patient = securityUtils.getCurrentPatient();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(patientService.bookAppointment(patient, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/appointments")
    public ResponseEntity<List<AppointmentView>> getAppointments() {
        return ResponseEntity.ok(patientService.getAppointments(securityUtils.getCurrentPatient()));
    }

    @PostMapping("/consents")
    public ResponseEntity<ConsentView> updateConsent(
            @Valid @RequestBody UpdateConsentRequest request,
            HttpServletRequest httpReq) {
        Patient patient = securityUtils.getCurrentPatient();
        return ResponseEntity.ok(patientService.updateConsent(patient, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/notifications/{id}/read")
    public ResponseEntity<Map<String, String>> markNotificationRead(@PathVariable Long id) {
        Patient patient = securityUtils.getCurrentPatient();
        notificationService.markRead(id, patient.getUser().getId());
        return ResponseEntity.ok(Map.of("status", "READ"));
    }

    @GetMapping("/access-history")
    public ResponseEntity<?> getMedicalRecordAccessHistory() {
        Patient patient = securityUtils.getCurrentPatient();
        return ResponseEntity.ok(auditLogRepository.findByEntityIdOrderByCreatedAtDesc(patient.getPatientUid()));
    }
}
