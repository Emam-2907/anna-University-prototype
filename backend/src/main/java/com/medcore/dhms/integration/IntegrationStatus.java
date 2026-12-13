package com.medcore.dhms.integration;

import java.util.List;

public record IntegrationStatus(
        String id,
        String name,
        String category,
        String status,
        boolean configured,
        List<String> missingCredentials,
        String details
) {}
