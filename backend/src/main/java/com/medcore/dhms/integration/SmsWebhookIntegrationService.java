package com.medcore.dhms.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class SmsWebhookIntegrationService implements IntegrationProvider {

    private final String webhookUrl;
    private final String apiKey;
    private final HttpClient httpClient;

    public SmsWebhookIntegrationService(
            @Value("${dhms.integrations.sms.webhook-url:}") String webhookUrl,
            @Value("${dhms.integrations.sms.api-key:}") String apiKey) {
        this.webhookUrl = webhookUrl == null ? "" : webhookUrl.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    @Override
    public IntegrationStatus getStatus() {
        List<String> missing = new ArrayList<>();
        if (webhookUrl.isEmpty()) missing.add("DHMS_SMS_WEBHOOK_URL");
        if (apiKey.isEmpty()) missing.add("DHMS_SMS_API_KEY");
        boolean configured = missing.isEmpty();
        return new IntegrationStatus(
                "sms-emergency-gateway",
                "Emergency SMS Alert Gateway",
                "TELECOM_ALERTS",
                configured ? "CONFIGURED" : "NOT_CONFIGURED",
                configured,
                missing,
                configured
                        ? "SMS webhook gateway active."
                        : "Awaiting SMS provider webhook URL and API key via environment variables."
        );
    }

    public boolean dispatchEmergencyAlert(String phone, String message) {
        if (!getStatus().configured()) {
            return false;
        }
        try {
            String safePhone = phone.replace("\"", "");
            String safeMsg = message.replace("\"", "'");
            String payload = "{\"to\":\"" + safePhone + "\",\"message\":\"" + safeMsg + "\"}";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            return resp.statusCode() >= 200 && resp.statusCode() < 300;
        } catch (Exception ex) {
            return false;
        }
    }
}
