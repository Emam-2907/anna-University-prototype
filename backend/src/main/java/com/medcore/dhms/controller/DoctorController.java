package com.medcore.dhms.controller;

import com.medcore.dhms.dto.DoctorDtos.*;
import com.medcore.dhms.dto.PatientDtos.*;
import com.medcore.dhms.entity.Doctor;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.DoctorService;
import com.medcore.dhms.service.EmergencyService;
import com.medcore.dhms.service.NotificationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/doctor")
public class DoctorController {

    private final SecurityUtils securityUtils;
    private final DoctorService doctorService;
    private final EmergencyService emergencyService;
    private final NotificationService notificationService;

    public DoctorController(
            SecurityUtils securityUtils,
            DoctorService doctorService,
            EmergencyService emergencyService,
            NotificationService notificationService) {
        this.securityUtils = securityUtils;
        this.doctorService = doctorService;
        this.emergencyService = emergencyService;
        this.notificationService = notificationService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<Map<String, Object>> getDashboard() {
        Doctor doctor = securityUtils.getCurrentDoctor();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("profile", doctorService.getProfile(doctor));
        data.put("schedule", doctorService.getSchedule(doctor));
        data.put("patients", doctorService.getAuthorizedPatients(doctor));
        data.put("emergencyCases", emergencyService.listCases());
        data.put("notifications", notificationService.getForUser(doctor.getUser().getId()));
        return ResponseEntity.ok(data);
    }

    @PutMapping("/availability")
    public ResponseEntity<DoctorSummaryView> updateAvailability(
            @Valid @RequestBody UpdateDoctorAvailabilityRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(doctorService.updateAvailability(doctor, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/patients/{patientId}/dossier")
    public ResponseEntity<Map<String, Object>> getPatientDossier(
            @PathVariable Long patientId,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(doctorService.getAuthorizedPatientDossier(doctor, patientId, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/consultations")
    public ResponseEntity<MedicalRecordView> createConsultation(
            @Valid @RequestBody CreateConsultationRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(doctorService.createConsultation(doctor, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/prescriptions")
    public ResponseEntity<PrescriptionView> createPrescription(
            @Valid @RequestBody CreatePrescriptionRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(doctorService.createPrescription(doctor, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/reports")
    public ResponseEntity<MedicalReportView> recommendTest(
            @Valid @RequestBody RecommendTestRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(doctorService.recommendTest(doctor, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/reports/{reportId}")
    public ResponseEntity<MedicalReportView> updateReport(
            @PathVariable Long reportId,
            @Valid @RequestBody UpdateReportResultRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(doctorService.updateReportResult(doctor, reportId, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/patients/{patientId}/status")
    public ResponseEntity<PatientProfileView> updatePatientStatus(
            @PathVariable Long patientId,
            @Valid @RequestBody UpdatePatientStatusRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(doctorService.updatePatientStatus(doctor, patientId, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/appointments/{appointmentId}/status")
    public ResponseEntity<AppointmentView> updateAppointmentStatus(
            @PathVariable Long appointmentId,
            @Valid @RequestBody UpdateAppointmentStatusRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(doctorService.updateAppointmentStatus(doctor, appointmentId, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/notifications/{id}/read")
    public ResponseEntity<Map<String, String>> markNotificationRead(@PathVariable Long id) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        notificationService.markRead(id, doctor.getUser().getId());
        return ResponseEntity.ok(Map.of("status", "READ"));
    }
}
