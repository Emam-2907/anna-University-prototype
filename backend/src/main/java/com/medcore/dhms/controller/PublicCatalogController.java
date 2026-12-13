package com.medcore.dhms.controller;

import com.medcore.dhms.dto.PatientDtos.DoctorSummaryView;
import com.medcore.dhms.entity.Medicine;
import com.medcore.dhms.repository.MedicineRepository;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.DemoScenarioService;
import com.medcore.dhms.service.PatientService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class PublicCatalogController {

    private final PatientService patientService;
    private final MedicineRepository medicineRepository;
    private final DemoScenarioService demoScenarioService;

    public PublicCatalogController(
            PatientService patientService,
            MedicineRepository medicineRepository,
            DemoScenarioService demoScenarioService) {
        this.patientService = patientService;
        this.medicineRepository = medicineRepository;
        this.demoScenarioService = demoScenarioService;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "service", "MedCore Digital Healthcare Management System - Phase 1",
                "timestamp", Instant.now().toString()
        ));
    }

    @GetMapping("/public/doctors")
    public ResponseEntity<List<DoctorSummaryView>> listDoctors() {
        return ResponseEntity.ok(patientService.listAvailableDoctors());
    }

    @GetMapping("/public/medicines")
    public ResponseEntity<List<Medicine>> listMedicines() {
        return ResponseEntity.ok(medicineRepository.findByActiveTrueOrderByGenericNameAsc());
    }

    @PostMapping("/public/demo-bootstrap")
    public ResponseEntity<Map<String, Object>> bootstrapDemoScenario(HttpServletRequest httpReq) {
        return ResponseEntity.ok(demoScenarioService.ensureJudgeDemoData(
                SecurityUtils.extractClientIp(httpReq),
                httpReq.getHeader("User-Agent")
        ));
    }
}
