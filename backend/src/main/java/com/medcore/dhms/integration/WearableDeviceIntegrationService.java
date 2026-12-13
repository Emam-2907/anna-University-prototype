package com.medcore.dhms.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class WearableDeviceIntegrationService implements IntegrationProvider {

    private final String deviceApiKey;

    public WearableDeviceIntegrationService(@Value("${dhms.integrations.device.api-key:}") String deviceApiKey) {
        this.deviceApiKey = deviceApiKey == null ? "" : deviceApiKey.trim();
    }

    @Override
    public IntegrationStatus getStatus() {
        boolean configured = !deviceApiKey.isEmpty();
        return new IntegrationStatus(
                "wearable-telemetry-gateway",
                "Medical Device & Wearable Telemetry Ingestion",
                "IOMT_DEVICES",
                configured ? "CONFIGURED" : "NOT_CONFIGURED",
                configured,
                configured ? List.of() : List.of("DHMS_DEVICE_API_KEY"),
                configured
                        ? "Authenticated telemetry ingestion active on /api/monitoring/device-ingest."
                        : "Manual clinician vital entry active; set DHMS_DEVICE_API_KEY to accept external wearable/monitor feeds."
        );
    }

    public boolean isValidDeviceKey(String providedKey) {
        return !deviceApiKey.isEmpty() && deviceApiKey.equals(providedKey);
    }
}
