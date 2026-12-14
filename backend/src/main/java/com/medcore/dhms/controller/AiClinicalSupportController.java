package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.AiAnalyzeRequest;
import com.medcore.dhms.dto.Phase2Dtos.AiReviewRequest;
import com.medcore.dhms.entity.AiAnalysisRecord;
import com.medcore.dhms.entity.Doctor;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.AiClinicalSupportService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ai")
public class AiClinicalSupportController {

    private final AiClinicalSupportService aiService;
    private final SecurityUtils securityUtils;

    public AiClinicalSupportController(AiClinicalSupportService aiService, SecurityUtils securityUtils) {
        this.aiService = aiService;
        this.securityUtils = securityUtils;
    }

    @PostMapping("/analyze")
    public ResponseEntity<AiAnalysisRecord> analyze(
            @Valid @RequestBody AiAnalyzeRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(aiService.generateAdvisoryAnalysis(doctor, request, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/patient/{patientId}")
    public ResponseEntity<List<AiAnalysisRecord>> getPatientAnalyses(
            @PathVariable Long patientId,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(aiService.getForPatient(patientId, doctor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PutMapping("/records/{analysisId}/review")
    public ResponseEntity<AiAnalysisRecord> review(
            @PathVariable Long analysisId,
            @Valid @RequestBody AiReviewRequest request,
            HttpServletRequest httpReq) {
        Doctor doctor = securityUtils.getCurrentDoctor();
        return ResponseEntity.ok(aiService.reviewAnalysis(analysisId, doctor, request, SecurityUtils.extractClientIp(httpReq)));
    }
}
