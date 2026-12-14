package com.medcore.dhms.integration;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class IntegrationRegistryService {

    private static final Map<String, String> FRIENDLY_MISSING = Map.ofEntries(
            Map.entry("DHMS_SMTP_HOST", "SMTP Mail Host"),
            Map.entry("DHMS_SMTP_USERNAME", "SMTP Username"),
            Map.entry("DHMS_SMTP_PASSWORD", "SMTP Password"),
            Map.entry("DHMS_SMS_WEBHOOK_URL", "SMS Webhook Endpoint"),
            Map.entry("DHMS_SMS_API_KEY", "SMS Provider API Key"),
            Map.entry("DHMS_FHIR_BASE_URL", "ABDM/FHIR Server URL"),
            Map.entry("DHMS_FHIR_BEARER_TOKEN", "ABDM/FHIR Bearer Token"),
            Map.entry("DHMS_PAYMENT_GATEWAY_URL", "Payment Gateway Endpoint"),
            Map.entry("DHMS_PAYMENT_GATEWAY_KEY", "Payment Gateway API Key"),
            Map.entry("DHMS_GEMINI_API_KEY", "Gemini AI API Key"),
            Map.entry("DHMS_DEVICE_API_KEY", "Telemetry Device API Key"),
            Map.entry("DHMS_TURN_URL", "TURN Relay Server (Optional)"),
            Map.entry("DHMS_TURN_USERNAME", "TURN Username (Optional)"),
            Map.entry("DHMS_TURN_CREDENTIAL", "TURN Credential (Optional)")
    );

    private final List<IntegrationProvider> providers;

    public IntegrationRegistryService(List<IntegrationProvider> providers) {
        this.providers = providers;
    }

    public List<IntegrationStatus> getAllStatuses() {
        return providers.stream()
                .map(p -> sanitize(p.getStatus(), true))
                .toList();
    }

    public List<IntegrationStatus> getAllSanitizedStatuses(boolean isAdmin) {
        return providers.stream()
                .map(p -> sanitize(p.getStatus(), isAdmin))
                .toList();
    }

    public IntegrationStatus sanitize(IntegrationStatus raw, boolean isAdmin) {
        String cleanStatus = switch (raw.status()) {
            case "CONFIGURED" -> "Active";
            case "STUN_ONLY" -> "Standby (P2P STUN)";
            case "BINARY_NOT_BUILT", "NOT_CONFIGURED" -> "Setup Required";
            default -> raw.status();
        };

        String cleanDetails = switch (raw.id()) {
            case "cpp-triage-engine" -> raw.configured()
                    ? "Native C++17 clinical acuity engine online (advisory scoring)."
                    : "Deterministic clinical acuity engine active.";
            case "webrtc-telemedicine" -> raw.configured() && "CONFIGURED".equals(raw.status())
                    ? "WebRTC encrypted P2P consultation & TURN relay active."
                    : "WebRTC encrypted peer-to-peer consultation active via STUN (optional TURN relay for strict NAT).";
            case "wearable-telemetry-gateway" -> raw.configured()
                    ? "Authenticated wearable/device vital feed active."
                    : "Manual clinical vital entry active; optional device feed awaiting administrator configuration.";
            case "payment-gateway" -> raw.configured()
                    ? "External UPI / Card checkout gateway active."
                    : "Hospital billing counter settlement active; optional online checkout gateway pending setup.";
            case "smtp-email" -> raw.configured()
                    ? "Clinical notification email relay active."
                    : "In-app notifications active; email relay awaiting administrator configuration.";
            case "sms-emergency-gateway" -> raw.configured()
                    ? "Emergency SMS dispatch gateway active."
                    : "In-app escalation active; SMS gateway awaiting administrator configuration.";
            case "gemini-clinical-ai" -> raw.configured()
                    ? "AI clinical decision support active (advisory-only; physician review required)."
                    : "Deterministic clinical rule engine active (advisory-only; physician review required).";
            case "abdm-fhir-gateway" -> raw.configured()
                    ? "ABDM / HL7 FHIR clinical exchange connected."
                    : "Local medical records active; optional external FHIR sync awaiting setup.";
            default -> raw.details();
        };

        List<String> cleanMissing = isAdmin
                ? raw.missingCredentials().stream().map(k -> FRIENDLY_MISSING.getOrDefault(k, "Administrator Setup Required")).distinct().toList()
                : List.of();

        return new IntegrationStatus(
                raw.id(),
                raw.name(),
                raw.category(),
                cleanStatus,
                raw.configured(),
                cleanMissing,
                cleanDetails
        );
    }
}

