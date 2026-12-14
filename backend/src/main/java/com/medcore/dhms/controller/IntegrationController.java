package com.medcore.dhms.controller;

import com.medcore.dhms.integration.IntegrationRegistryService;
import com.medcore.dhms.integration.IntegrationStatus;
import com.medcore.dhms.security.SecurityUtils;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/integrations")
public class IntegrationController {

    private final IntegrationRegistryService registryService;
    private final SecurityUtils securityUtils;

    public IntegrationController(IntegrationRegistryService registryService, SecurityUtils securityUtils) {
        this.registryService = registryService;
        this.securityUtils = securityUtils;
    }

    @GetMapping("/status")
    public ResponseEntity<List<IntegrationStatus>> getIntegrationStatuses() {
        boolean isAdmin = "ROLE_ADMIN".equals(securityUtils.getCurrentUser().getRole().getName());
        return ResponseEntity.ok(registryService.getAllSanitizedStatuses(isAdmin));
    }
}

