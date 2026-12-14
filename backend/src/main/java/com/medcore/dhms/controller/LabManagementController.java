package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.BookLabTestRequest;
import com.medcore.dhms.dto.Phase2Dtos.LabDoctorReviewRequest;
import com.medcore.dhms.dto.Phase2Dtos.UpdateLabStatusRequest;
import com.medcore.dhms.entity.Doctor;
import com.medcore.dhms.entity.LabReport;
import com.medcore.dhms.entity.LabTest;
import com.medcore.dhms.entity.Patient;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.repository.PatientRepository;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.LabManagementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/lab")
public class LabManagementController {

    private final LabManagementService labService;
    private final SecurityUtils securityUtils;
    private final PatientRepository patientRepository;

    public LabManagementController(
            LabManagementService labService,
            SecurityUtils securityUtils,
            PatientRepository patientRepository) {
        this.labService = labService;
        this.securityUtils = securityUtils;
        this.patientRepository = patientRepository;
    }

    @GetMapping("/catalog")
    public ResponseEntity<List<LabTest>> catalog() {
        return ResponseEntity.ok(labService.listCatalog());
    }

    @GetMapping("/reports")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_NURSE','ROLE_ADMIN')")
    public ResponseEntity<List<LabReport>> listAll() {
        return ResponseEntity.ok(labService.getReportsForActor(securityUtils.getCurrentUser()));
    }

    @GetMapping("/patient/my")
    @PreAuthorize("hasAuthority('ROLE_PATIENT')")
    public ResponseEntity<List<LabReport>> myLabReports() {
        Patient patient = securityUtils.getCurrentPatient();
        return ResponseEntity.ok(labService.getPatientReports(patient.getId()));
    }

    @PostMapping("/reports")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_ADMIN','ROLE_PATIENT')")
    public ResponseEntity<LabReport> bookTest(
            @Valid @RequestBody BookLabTestRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        BookLabTestRequest effectiveReq = request;
        if ("ROLE_PATIENT".equals(actor.getRole().getName())) {
            Patient p = securityUtils.getCurrentPatient();
            effectiveReq = new BookLabTestRequest(p.getId(), request.labTestId(), request.doctorId(), request.medicalRecordId());
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(labService.bookTest(effectiveReq, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/reports/{id}/status")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_NURSE','ROLE_ADMIN')")
    public ResponseEntity<LabReport> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateLabStatusRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.ok(labService.updateSampleStatus(id, request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping(value = "/reports/{id}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_ADMIN')")
    public ResponseEntity<LabReport> uploadResult(
            @PathVariable Long id,
            @RequestParam("resultSummary") String resultSummary,
            @RequestParam("abnormalityFlag") String abnormalityFlag,
            @RequestParam(value = "file", required = false) MultipartFile file,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.ok(labService.uploadResultAndDocument(
                id, resultSummary, abnormalityFlag, file, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/reports/{id}/review")
    @PreAuthorize("hasAuthority('ROLE_DOCTOR')")
    public ResponseEntity<LabReport> doctorReview(
            @PathVariable Long id,
            @Valid @RequestBody LabDoctorReviewRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(labService.doctorReviewReport(id, doctor, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/reports/{id}/document")
    public ResponseEntity<byte[]> downloadDocument(@PathVariable Long id, HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        Patient actingPatient = "ROLE_PATIENT".equals(actor.getRole().getName())
                ? patientRepository.findByUserId(actor.getId()).orElse(null)
                : null;
        LabManagementService.LoadedLabDocument doc = labService.loadAuthorizedDocument(
                id, actor, actingPatient, SecurityUtils.extractClientIp(httpReq));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + doc.filename().replace("\"", "") + "\"")
                .contentType(MediaType.parseMediaType(doc.mimeType()))
                .body(doc.bytes());
    }
}
