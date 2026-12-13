package com.medcore.dhms.integration;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class IntegrationRegistryService {

    private final List<IntegrationProvider> providers;

    public IntegrationRegistryService(List<IntegrationProvider> providers) {
        this.providers = providers;
    }

    public List<IntegrationStatus> getAllStatuses() {
        return providers.stream()
                .map(IntegrationProvider::getStatus)
                .toList();
    }
}
