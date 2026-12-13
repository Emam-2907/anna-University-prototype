package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.DispensePrescriptionRequest;
import com.medcore.dhms.dto.Phase2Dtos.RestockInventoryRequest;
import com.medcore.dhms.entity.PharmacyInventory;
import com.medcore.dhms.entity.Prescription;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.PharmacyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/pharmacy")
public class PharmacyController {

    private final PharmacyService pharmacyService;
    private final SecurityUtils securityUtils;

    public PharmacyController(PharmacyService pharmacyService, SecurityUtils securityUtils) {
        this.pharmacyService = pharmacyService;
        this.securityUtils = securityUtils;
    }

    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> overview() {
        return ResponseEntity.ok(pharmacyService.getInventoryOverview());
    }

    @PostMapping("/restock")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_ADMIN')")
    public ResponseEntity<PharmacyInventory> restock(
            @Valid @RequestBody RestockInventoryRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pharmacyService.restock(request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/dispense")
    @PreAuthorize("hasAnyAuthority('ROLE_DOCTOR','ROLE_ADMIN')")
    public ResponseEntity<Prescription> dispense(
            @Valid @RequestBody DispensePrescriptionRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.ok(pharmacyService.dispensePrescription(request, actor, SecurityUtils.extractClientIp(httpReq)));
    }
}
