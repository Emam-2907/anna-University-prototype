package com.medcore.dhms.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@Service
public class GeminiAiIntegrationService implements IntegrationProvider {

    private final String apiKey;
    private final String model;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GeminiAiIntegrationService(
            @Value("${dhms.integrations.gemini.api-key:}") String apiKey,
            @Value("${dhms.integrations.gemini.model:gemini-2.5-flash}") String model,
            ObjectMapper objectMapper) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null || model.isBlank() ? "gemini-2.5-flash" : model.trim();
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    }

    @Override
    public IntegrationStatus getStatus() {
        boolean configured = !apiKey.isEmpty();
        return new IntegrationStatus(
                "gemini-clinical-ai",
                "Google Gemini AI Clinical Decision Support",
                "AI_ASSIST",
                configured ? "CONFIGURED" : "NOT_CONFIGURED",
                configured,
                configured ? List.of() : List.of("DHMS_GEMINI_API_KEY"),
                configured
                        ? "Gemini model " + model + " configured (advisory suggestions only; physician approval required)."
                        : "Set DHMS_GEMINI_API_KEY for LLM clinical summarization; deterministic local safety engine active as fallback."
        );
    }

    public String requestAdvisoryCompletion(String systemPrompt, String patientContext) {
        if (apiKey.isEmpty()) {
            return null;
        }
        try {
            String url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + apiKey;
            Map<String, Object> payload = Map.of(
                    "contents", List.of(Map.of(
                            "role", "user",
                            "parts", List.of(Map.of("text", systemPrompt + "\n\nClinical Context:\n" + patientContext))
                    ))
            );
            String jsonBody = objectMapper.writeValueAsString(payload);
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                JsonNode root = objectMapper.readTree(resp.body());
                JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
                if (!textNode.isMissingNode() && !textNode.asText().isBlank()) {
                    return textNode.asText();
                }
            }
            return null;
        } catch (Exception ex) {
            return null;
        }
    }
}
