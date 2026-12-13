package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.*;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.NotificationService;
import com.medcore.dhms.service.NurseService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/nurse")
public class NurseController {

    private final NurseService nurseService;
    private final SecurityUtils securityUtils;
    private final NotificationService notificationService;

    public NurseController(
            NurseService nurseService,
            SecurityUtils securityUtils,
            NotificationService notificationService) {
        this.nurseService = nurseService;
        this.securityUtils = securityUtils;
        this.notificationService = notificationService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAuthority('ROLE_NURSE')")
    public ResponseEntity<Map<String, Object>> dashboard() {
        return ResponseEntity.ok(nurseService.getDashboard(securityUtils.getCurrentNurse()));
    }

    @PutMapping("/shift")
    @PreAuthorize("hasAuthority('ROLE_NURSE')")
    public ResponseEntity<Nurse> updateShift(
            @Valid @RequestBody NurseShiftRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(nurseService.updateShift(securityUtils.getCurrentNurse(), request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/vitals")
    @PreAuthorize("hasAuthority('ROLE_NURSE')")
    public ResponseEntity<HealthReading> recordVitals(
            @Valid @RequestBody RecordVitalsRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(nurseService.recordVitalsAsNurse(securityUtils.getCurrentNurse(), request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/mar")
    @PreAuthorize("hasAuthority('ROLE_NURSE')")
    public ResponseEntity<MedicationAdministration> recordMar(
            @Valid @RequestBody RecordMarRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(nurseService.recordMedicationAdministration(securityUtils.getCurrentNurse(), request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/patients/{patientId}/condition")
    @PreAuthorize("hasAuthority('ROLE_NURSE')")
    public ResponseEntity<Patient> updateCondition(
            @PathVariable Long patientId,
            @Valid @RequestBody NurseConditionUpdateRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(nurseService.updatePatientCondition(securityUtils.getCurrentNurse(), patientId, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/notifications/{id}/read")
    @PreAuthorize("hasAuthority('ROLE_NURSE')")
    public ResponseEntity<Map<String, String>> markRead(@PathVariable Long id) {
        Nurse nurse = securityUtils.getCurrentNurse();
        notificationService.markRead(id, nurse.getUser().getId());
        return ResponseEntity.ok(Map.of("status", "READ"));
    }
}
