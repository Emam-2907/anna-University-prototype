package com.medcore.dhms.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class CppTriageBridgeService implements IntegrationProvider {

    private final String binaryPath;
    private final ObjectMapper objectMapper;

    public CppTriageBridgeService(
            @Value("${dhms.cpp.triage-binary:../cpp-engine/triage_engine.exe}") String binaryPath,
            ObjectMapper objectMapper) {
        this.binaryPath = binaryPath;
        this.objectMapper = objectMapper;
    }

    public record TriageScoringResult(
            int priorityScore,
            String severityLevel,
            String rationale,
            String engineSource,
            boolean advisoryOnly
    ) {}

    @Override
    public IntegrationStatus getStatus() {
        File bin = resolveBinary();
        boolean available = bin != null && bin.exists() && bin.canExecute();
        return new IntegrationStatus(
                "cpp-triage-engine",
                "C++17 Emergency Triage Acuity Engine",
                "CLINICAL_COMPUTE",
                available ? "CONFIGURED" : "BINARY_NOT_BUILT",
                available,
                available ? List.of() : List.of("Compile cpp-engine/src/triage_engine.cpp or set DHMS_CPP_TRIAGE_BIN"),
                available
                        ? "Native C++17 binary active at " + bin.getAbsolutePath()
                        : "Native C++ binary not compiled on host; deterministic Java advisory scoring active until compiled."
        );
    }

    public TriageScoringResult evaluateTriage(
            int heartRate, int systolicBp, int spo2, double tempC, int age,
            String consciousness, boolean chestPain, boolean severeBleeding, boolean respiratoryDistress) {

        File bin = resolveBinary();
        if (bin != null && bin.exists() && bin.canExecute()) {
            try {
                ProcessBuilder pb = new ProcessBuilder(
                        bin.getAbsolutePath(),
                        "score",
                        String.valueOf(heartRate),
                        String.valueOf(systolicBp),
                        String.valueOf(spo2),
                        String.valueOf(tempC),
                        String.valueOf(age),
                        consciousness == null ? "ALERT" : consciousness,
                        chestPain ? "1" : "0",
                        severeBleeding ? "1" : "0",
                        respiratoryDistress ? "1" : "0"
                );
                pb.redirectErrorStream(true);
                Process proc = pb.start();
                boolean finished = proc.waitFor(2, TimeUnit.SECONDS);
                if (finished && proc.exitValue() == 0) {
                    String out = new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
                    JsonNode node = objectMapper.readTree(out);
                    return new TriageScoringResult(
                            node.path("priorityScore").asInt(),
                            node.path("severityLevel").asText("MODERATE"),
                            node.path("rationale").asText(),
                            "CPP_NATIVE_ENGINE",
                            true
                    );
                }
                proc.destroyForcibly();
            } catch (Exception ignored) {
                // Fall through cleanly to deterministic advisory fallback
            }
        }
        return deterministicFallback(heartRate, systolicBp, spo2, tempC, age,
                consciousness, chestPain, severeBleeding, respiratoryDistress);
    }

    private File resolveBinary() {
        if (binaryPath == null || binaryPath.isBlank()) return null;
        File f = new File(binaryPath);
        if (f.exists()) return f;
        File alt = new File("cpp-engine/triage_engine.exe");
        if (alt.exists()) return alt;
        File altUnix = new File("cpp-engine/triage_engine");
        return altUnix.exists() ? altUnix : f;
    }

    private TriageScoringResult deterministicFallback(
            int hr, int sbp, int spo2, double tempC, int age,
            String consciousness, boolean chestPain, boolean severeBleeding, boolean respiratoryDistress) {
        int score = 10;
        List<String> factors = new ArrayList<>();

        if (spo2 > 0 && spo2 < 88) {
            score += 35;
            factors.add("Severe hypoxemia (SpO2 < 88%)");
        } else if (spo2 > 0 && spo2 < 93) {
            score += 22;
            factors.add("Moderate hypoxemia (SpO2 88-92%)");
        }

        String avpu = consciousness == null ? "ALERT" : consciousness.toUpperCase();
        switch (avpu) {
            case "UNRESPONSIVE" -> { score += 40; factors.add("Unresponsive neurological state"); }
            case "PAIN" -> { score += 30; factors.add("Responds only to pain"); }
            case "VERBAL" -> { score += 18; factors.add("Altered responsiveness (Verbal)"); }
            default -> {}
        }

        if (sbp > 0 && sbp < 85) {
            score += 28;
            factors.add("Hypotensive shock risk (SBP < 85 mmHg)");
        } else if (sbp >= 190) {
            score += 20;
            factors.add("Hypertensive crisis range (SBP >= 190 mmHg)");
        } else if (sbp > 0 && sbp < 100) {
            score += 12;
            factors.add("Borderline hypotension");
        }

        if (hr > 0 && (hr < 45 || hr > 135)) {
            score += 22;
            factors.add("Critical heart rate range");
        } else if (hr > 0 && (hr < 55 || hr > 115)) {
            score += 10;
            factors.add("Abnormal heart rate");
        }

        if (tempC >= 40.0 || (tempC > 0 && tempC <= 34.5)) {
            score += 16;
            factors.add("Extreme core temperature");
        } else if (tempC >= 38.5) {
            score += 6;
            factors.add("High fever");
        }

        if (chestPain) { score += 20; factors.add("Acute chest pain flag"); }
        if (severeBleeding) { score += 25; factors.add("Active severe hemorrhage flag"); }
        if (respiratoryDistress) { score += 20; factors.add("Acute respiratory distress flag"); }
        if (age >= 75 || (age >= 0 && age <= 2)) { score += 6; factors.add("High-risk age group"); }

        score = Math.max(0, Math.min(100, score));
        String severity = score >= 75 ? "CRITICAL" : score >= 50 ? "HIGH" : score >= 28 ? "MODERATE" : "LOW";
        String rationale = factors.isEmpty()
                ? "Baseline vitals stable; clinical physician verification required."
                : String.join("; ", factors);

        return new TriageScoringResult(score, severity, rationale, "JAVA_ADVISORY_FALLBACK", true);
    }
}
