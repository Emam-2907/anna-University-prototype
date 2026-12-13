package com.medcore.dhms.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class WebRtcTurnIntegrationService implements IntegrationProvider {

    private final String stunUrl;
    private final String turnUrl;
    private final String turnUsername;
    private final String turnCredential;

    public WebRtcTurnIntegrationService(
            @Value("${dhms.webrtc.stun-url:stun:stun.l.google.com:19302}") String stunUrl,
            @Value("${dhms.webrtc.turn-url:}") String turnUrl,
            @Value("${dhms.webrtc.turn-username:}") String turnUsername,
            @Value("${dhms.webrtc.turn-credential:}") String turnCredential) {
        this.stunUrl = stunUrl == null ? "" : stunUrl.trim();
        this.turnUrl = turnUrl == null ? "" : turnUrl.trim();
        this.turnUsername = turnUsername == null ? "" : turnUsername.trim();
        this.turnCredential = turnCredential == null ? "" : turnCredential.trim();
    }

    @Override
    public IntegrationStatus getStatus() {
        boolean hasTurn = !turnUrl.isEmpty() && !turnUsername.isEmpty() && !turnCredential.isEmpty();
        return new IntegrationStatus(
                "webrtc-telemedicine",
                "WebRTC Peer-to-Peer Video Consultation & TURN Relay",
                "TELEMEDICINE",
                hasTurn ? "CONFIGURED" : "STUN_ONLY",
                !stunUrl.isEmpty(),
                hasTurn ? List.of() : List.of("DHMS_TURN_URL", "DHMS_TURN_USERNAME", "DHMS_TURN_CREDENTIAL"),
                hasTurn
                        ? "WebRTC signaling + STUN/TURN relay configured."
                        : "WebRTC peer-to-peer signaling active with STUN (" + stunUrl + "); configure TURN env vars for strict corporate NAT traversal."
        );
    }

    public List<Map<String, Object>> getIceServers() {
        List<Map<String, Object>> servers = new ArrayList<>();
        if (!stunUrl.isEmpty()) {
            servers.add(Map.of("urls", stunUrl));
        }
        if (!turnUrl.isEmpty() && !turnUsername.isEmpty() && !turnCredential.isEmpty()) {
            Map<String, Object> turn = new LinkedHashMap<>();
            turn.put("urls", turnUrl);
            turn.put("username", turnUsername);
            turn.put("credential", turnCredential);
            servers.add(turn);
        }
        return servers;
    }
}
