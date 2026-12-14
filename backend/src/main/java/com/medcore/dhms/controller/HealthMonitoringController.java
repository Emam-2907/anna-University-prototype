package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.DeviceVitalsIngestRequest;
import com.medcore.dhms.dto.Phase2Dtos.RecordVitalsRequest;
import com.medcore.dhms.entity.HealthReading;
import com.medcore.dhms.entity.MonitoringAlert;
import com.medcore.dhms.entity.Patient;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.HealthMonitoringService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/monitoring")
public class HealthMonitoringController {

    private final HealthMonitoringService monitoringService;
    private final SecurityUtils securityUtils;

    public HealthMonitoringController(HealthMonitoringService monitoringService, SecurityUtils securityUtils) {
        this.monitoringService = monitoringService;
        this.securityUtils = securityUtils;
    }

    @PostMapping("/readings")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_NURSE','ROLE_ADMIN')")
    public ResponseEntity<HealthReading> recordClinicalVitals(
            @Valid @RequestBody RecordVitalsRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(monitoringService.recordClinicalVitals(request, actor, "MANUAL_CLINICAL", SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/device-ingest")
    public ResponseEntity<HealthReading> ingestWearable(
            @RequestHeader(value = "X-Device-Api-Key", required = false) String apiKey,
            @Valid @RequestBody DeviceVitalsIngestRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(monitoringService.ingestWearableReading(apiKey, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/my")
    @PreAuthorize("hasAuthority('ROLE_PATIENT')")
    public ResponseEntity<Map<String, Object>> getMyMonitoring() {
        Patient patient = securityUtils.getCurrentPatient();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("readings", monitoringService.getPatientReadings(patient.getId()));
        out.put("alerts", monitoringService.getPatientAlerts(patient.getId()));
        return ResponseEntity.ok(out);
    }

    @GetMapping("/patient/{patientId}")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_NURSE','ROLE_ADMIN')")
    public ResponseEntity<Map<String, Object>> getPatientMonitoring(
            @PathVariable Long patientId,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("readings", monitoringService.getAuthorizedPatientReadings(patientId, actor, SecurityUtils.extractClientIp(httpReq)));
        out.put("alerts", monitoringService.getPatientAlerts(patientId));
        return ResponseEntity.ok(out);
    }

    @GetMapping("/alerts")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_NURSE','ROLE_ADMIN')")
    public ResponseEntity<List<MonitoringAlert>> getOpenAlerts() {
        return ResponseEntity.ok(monitoringService.getOpenAlertsForActor(securityUtils.getCurrentUser()));
    }

    @PostMapping("/alerts/{alertId}/acknowledge")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_NURSE','ROLE_ADMIN')")
    public ResponseEntity<MonitoringAlert> acknowledgeAlert(@PathVariable Long alertId, HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.ok(monitoringService.acknowledgeAlert(alertId, actor, SecurityUtils.extractClientIp(httpReq)));
    }
}
