package com.medcore.dhms.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class PaymentGatewayIntegrationService implements IntegrationProvider {

    private final String gatewayUrl;
    private final String apiKey;

    public PaymentGatewayIntegrationService(
            @Value("${dhms.integrations.payment.gateway-url:}") String gatewayUrl,
            @Value("${dhms.integrations.payment.api-key:}") String apiKey) {
        this.gatewayUrl = gatewayUrl == null ? "" : gatewayUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    @Override
    public IntegrationStatus getStatus() {
        List<String> missing = new ArrayList<>();
        if (gatewayUrl.isEmpty()) missing.add("DHMS_PAYMENT_GATEWAY_URL");
        if (apiKey.isEmpty()) missing.add("DHMS_PAYMENT_GATEWAY_KEY");
        boolean configured = missing.isEmpty();
        return new IntegrationStatus(
                "payment-gateway",
                "External UPI / Card Payment Gateway",
                "BILLING_PAYMENTS",
                configured ? "CONFIGURED" : "NOT_CONFIGURED",
                configured,
                missing,
                configured
                        ? "External gateway configured at " + gatewayUrl
                        : "Hospital counter / direct settlement active; set gateway env vars for online checkout webhooks."
        );
    }
}
