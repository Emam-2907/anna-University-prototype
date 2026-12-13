package com.medcore.dhms.controller;

import com.medcore.dhms.integration.IntegrationRegistryService;
import com.medcore.dhms.integration.IntegrationStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/integrations")
public class IntegrationController {

    private final IntegrationRegistryService registryService;

    public IntegrationController(IntegrationRegistryService registryService) {
        this.registryService = registryService;
    }

    @GetMapping("/status")
    public ResponseEntity<List<IntegrationStatus>> getIntegrationStatuses() {
        return ResponseEntity.ok(registryService.getAllStatuses());
    }
}
