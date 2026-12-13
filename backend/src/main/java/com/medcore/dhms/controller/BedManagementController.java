package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.AdmitPatientRequest;
import com.medcore.dhms.dto.Phase2Dtos.DischargePatientRequest;
import com.medcore.dhms.entity.Admission;
import com.medcore.dhms.entity.Discharge;
import com.medcore.dhms.entity.Doctor;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.repository.DoctorRepository;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.BedManagementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/beds")
public class BedManagementController {

    private final BedManagementService bedService;
    private final SecurityUtils securityUtils;
    private final DoctorRepository doctorRepository;

    public BedManagementController(
            BedManagementService bedService,
            SecurityUtils securityUtils,
            DoctorRepository doctorRepository) {
        this.bedService = bedService;
        this.securityUtils = securityUtils;
        this.doctorRepository = doctorRepository;
    }

    @GetMapping
    public ResponseEntity<Map<String, Object>> overview() {
        return ResponseEntity.ok(bedService.getBedOverview());
    }

    @PostMapping("/admit")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_ADMIN')")
    public ResponseEntity<Admission> admit(
            @Valid @RequestBody AdmitPatientRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bedService.admitPatient(request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/admissions/{admissionId}/discharge")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_ADMIN')")
    public ResponseEntity<Discharge> discharge(
            @PathVariable Long admissionId,
            @Valid @RequestBody DischargePatientRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        Doctor doctor = doctorRepository.findByUserId(actor.getId()).orElse(null);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bedService.dischargePatient(admissionId, request, doctor, actor, SecurityUtils.extractClientIp(httpReq)));
    }
}
