package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.CompleteTelemedicineRequest;
import com.medcore.dhms.dto.Phase2Dtos.CreateTelemedicineRequest;
import com.medcore.dhms.dto.Phase2Dtos.WebRtcSignalRequest;
import com.medcore.dhms.entity.Doctor;
import com.medcore.dhms.entity.Patient;
import com.medcore.dhms.entity.TelemedicineSession;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.repository.PatientRepository;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.TelemedicineService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/telemedicine")
public class TelemedicineController {

    private final TelemedicineService telemedicineService;
    private final SecurityUtils securityUtils;
    private final PatientRepository patientRepository;

    public TelemedicineController(
            TelemedicineService telemedicineService,
            SecurityUtils securityUtils,
            PatientRepository patientRepository) {
        this.telemedicineService = telemedicineService;
        this.securityUtils = securityUtils;
        this.patientRepository = patientRepository;
    }

    @GetMapping("/config")
    public ResponseEntity<Map<String, Object>> rtcConfig() {
        return ResponseEntity.ok(telemedicineService.getRtcConfiguration());
    }

    @GetMapping("/sessions")
    public ResponseEntity<List<TelemedicineSession>> mySessions() {
        return ResponseEntity.ok(telemedicineService.getMySessions(securityUtils.getCurrentUser()));
    }

    @GetMapping("/sessions/{id}")
    public ResponseEntity<TelemedicineSession> getSession(@PathVariable Long id) {
        return ResponseEntity.ok(telemedicineService.getSessionForParticipant(id, securityUtils.getCurrentUser()));
    }

    @PostMapping("/sessions")
    public ResponseEntity<TelemedicineSession> schedule(
            @Valid @RequestBody CreateTelemedicineRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        Patient actingPatient = "ROLE_PATIENT".equals(actor.getRole().getName())
                ? patientRepository.findByUserId(actor.getId()).orElse(null)
                : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(telemedicineService.scheduleSession(request, actor, actingPatient, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/sessions/{id}/signal")
    public ResponseEntity<TelemedicineSession> signal(
            @PathVariable Long id,
            @Valid @RequestBody WebRtcSignalRequest request,
            HttpServletRequest httpReq) {
        return ResponseEntity.ok(telemedicineService.updateSignal(id, request, securityUtils.getCurrentUser(), SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/sessions/{id}/complete")
    @PreAuthorize("hasAuthority('ROLE_DOCTOR')")
    public ResponseEntity<TelemedicineSession> complete(
            @PathVariable Long id,
            @Valid @RequestBody CompleteTelemedicineRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(telemedicineService.completeSession(id, request, doctor, SecurityUtils.extractClientIp(httpReq)));
    }
}
