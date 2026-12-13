package com.medcore.dhms.controller;

import com.medcore.dhms.dto.EmergencyDtos.*;
import com.medcore.dhms.dto.PatientDtos.DoctorSummaryView;
import com.medcore.dhms.dto.Phase2Dtos.EmergencyDispatchRequest;
import com.medcore.dhms.entity.EmergencyAssignment;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.EmergencyDispatchService;
import com.medcore.dhms.service.EmergencyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/emergency")
public class EmergencyController {

    private final EmergencyService emergencyService;
    private final EmergencyDispatchService dispatchService;
    private final SecurityUtils securityUtils;

    public EmergencyController(
            EmergencyService emergencyService,
            EmergencyDispatchService dispatchService,
            SecurityUtils securityUtils) {
        this.emergencyService = emergencyService;
        this.dispatchService = dispatchService;
        this.securityUtils = securityUtils;
    }

    @GetMapping("/cases")
    public ResponseEntity<List<EmergencyCaseView>> listCases() {
        return ResponseEntity.ok(emergencyService.listCases());
    }

    @PostMapping("/cases")
    public ResponseEntity<EmergencyCaseView> registerCase(
            @Valid @RequestBody RegisterEmergencyRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(emergencyService.registerEmergency(request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/doctors")
    public ResponseEntity<List<DoctorSummaryView>> listEmergencyDoctors() {
        return ResponseEntity.ok(emergencyService.listEmergencyDoctors());
    }

    @PutMapping("/cases/{caseId}/assign")
    public ResponseEntity<EmergencyCaseView> assignDoctor(
            @PathVariable Long caseId,
            @Valid @RequestBody AssignEmergencyDoctorRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.ok(emergencyService.assignDoctor(caseId, request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/cases/{caseId}")
    public ResponseEntity<EmergencyCaseView> updateCase(
            @PathVariable Long caseId,
            @Valid @RequestBody UpdateEmergencyCaseRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.ok(emergencyService.updateCase(caseId, request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/dispatch")
    public ResponseEntity<List<EmergencyAssignment>> listDispatches() {
        return ResponseEntity.ok(dispatchService.listDispatches());
    }

    @PostMapping("/dispatch")
    public ResponseEntity<EmergencyAssignment> coordinateDispatch(
            @Valid @RequestBody EmergencyDispatchRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(dispatchService.coordinateResponse(request, actor, SecurityUtils.extractClientIp(httpReq)));
    }
}
