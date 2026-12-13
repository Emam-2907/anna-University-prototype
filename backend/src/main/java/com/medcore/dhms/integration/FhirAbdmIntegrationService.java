package com.medcore.dhms.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class FhirAbdmIntegrationService implements IntegrationProvider {

    private final String baseUrl;
    private final String bearerToken;

    public FhirAbdmIntegrationService(
            @Value("${dhms.integrations.fhir.base-url:}") String baseUrl,
            @Value("${dhms.integrations.fhir.bearer-token:}") String bearerToken) {
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim();
        this.bearerToken = bearerToken == null ? "" : bearerToken.trim();
    }

    @Override
    public IntegrationStatus getStatus() {
        List<String> missing = new ArrayList<>();
        if (baseUrl.isEmpty()) missing.add("DHMS_FHIR_BASE_URL");
        if (bearerToken.isEmpty()) missing.add("DHMS_FHIR_BEARER_TOKEN");
        boolean configured = missing.isEmpty();
        return new IntegrationStatus(
                "abdm-fhir-gateway",
                "ABDM / HL7 FHIR Health Exchange",
                "INTEROPERABILITY",
                configured ? "CONFIGURED" : "NOT_CONFIGURED",
                configured,
                missing,
                configured
                        ? "Connected to FHIR endpoint " + baseUrl
                        : "Configure ABDM / FHIR sandbox endpoint and bearer token for external record sync."
        );
    }
}
