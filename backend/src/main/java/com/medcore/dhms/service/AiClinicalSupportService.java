package com.medcore.dhms.service;

import com.medcore.dhms.dto.Phase2Dtos.AiAnalyzeRequest;
import com.medcore.dhms.dto.Phase2Dtos.AiReviewRequest;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.integration.GeminiAiIntegrationService;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class AiClinicalSupportService {

    private final AiAnalysisRecordRepository aiRepository;
    private final PatientRepository patientRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final MedicalReportRepository medicalReportRepository;
    private final HealthReadingRepository healthReadingRepository;
    private final GeminiAiIntegrationService geminiService;
    private final AuditLogService auditLogService;
    private final DoctorService doctorService;

    public AiClinicalSupportService(
            AiAnalysisRecordRepository aiRepository,
            PatientRepository patientRepository,
            MedicalRecordRepository medicalRecordRepository,
            PrescriptionRepository prescriptionRepository,
            MedicalReportRepository medicalReportRepository,
            HealthReadingRepository healthReadingRepository,
            GeminiAiIntegrationService geminiService,
            AuditLogService auditLogService,
            DoctorService doctorService) {
        this.aiRepository = aiRepository;
        this.patientRepository = patientRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.medicalReportRepository = medicalReportRepository;
        this.healthReadingRepository = healthReadingRepository;
        this.geminiService = geminiService;
        this.auditLogService = auditLogService;
        this.doctorService = doctorService;
    }

    @Transactional
    public AiAnalysisRecord generateAdvisoryAnalysis(Doctor doctor, AiAnalyzeRequest req, String ipAddress) {
        Patient patient = doctorService.requireAuthorizedPatient(doctor, req.patientId(), ipAddress);

        List<MedicalRecord> records = medicalRecordRepository.findByPatientIdOrderByVisitDateDesc(patient.getId());
        List<Prescription> prescriptions = prescriptionRepository.findByPatientIdOrderByPrescribedAtDesc(patient.getId());
        List<MedicalReport> reports = medicalReportRepository.findByPatientIdOrderByRecommendedAtDesc(patient.getId());
        List<HealthReading> readings = healthReadingRepository.findTop20ByPatientIdOrderByRecordedAtDesc(patient.getId());

        String context = buildDeidentifiedContext(patient, records, prescriptions, reports, readings);
        String systemPrompt = "You are a clinical decision support assistant. Provide an ADVISORY-ONLY "
                + req.analysisType() + " summary in concise bullet points. Never diagnose autonomously or prescribe medications; state clearly that a licensed physician must review and approve.";

        String geminiResponse = geminiService.requestAdvisoryCompletion(systemPrompt, context);
        DeterministicAssessment deterministic = buildDeterministicAnalysis(req.analysisType(), patient, records, prescriptions, reports, readings);

        AiAnalysisRecord record = new AiAnalysisRecord();
        record.setPatient(patient);
        record.setRequestedByDoctor(doctor);
        record.setAnalysisType(req.analysisType());
        record.setInputSummary(context);
        record.setRiskLevel(deterministic.riskLevel());
        record.setAdvisoryOnly(true);
        record.setApprovalStatus("PENDING_DOCTOR_REVIEW");

        if (geminiResponse != null && !geminiResponse.isBlank()) {
            record.setEngineSource("GEMINI_AI_ADVISORY");
            record.setAiSuggestion("[ADVISORY SUGGESTION – REQUIRES DOCTOR APPROVAL]\n" + geminiResponse.trim()
                    + "\n\nSafety Cross-Check: " + deterministic.suggestion());
        } else {
            record.setEngineSource("CLINICAL_RULE_ENGINE");
            record.setAiSuggestion("[ADVISORY SUGGESTION – REQUIRES DOCTOR APPROVAL]\n" + deterministic.suggestion());
        }

        record = aiRepository.save(record);

        auditLogService.record(doctor.getUser(), "AI_ANALYSIS_GENERATED", "AI_ANALYSIS", String.valueOf(record.getId()),
                "Type=" + req.analysisType() + " source=" + record.getEngineSource() + " patient=" + patient.getPatientUid(), ipAddress);
        return record;
    }

    @Transactional
    public AiAnalysisRecord reviewAnalysis(Long analysisId, Doctor doctor, AiReviewRequest req, String ipAddress) {
        AiAnalysisRecord record = aiRepository.findById(analysisId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "AI analysis record not found"));
        doctorService.requireAuthorizedPatient(doctor, record.getPatient().getId(), ipAddress);

        record.setApprovalStatus(req.approvalStatus());
        record.setReviewedByDoctorId(doctor.getId());
        record.setDoctorNotes(req.doctorNotes());
        record.setReviewedAt(Instant.now());
        record = aiRepository.save(record);

        auditLogService.record(doctor.getUser(), "AI_ANALYSIS_REVIEWED", "AI_ANALYSIS", String.valueOf(analysisId),
                "Doctor decision=" + req.approvalStatus(), ipAddress);
        return record;
    }

    @Transactional(readOnly = true)
    public List<AiAnalysisRecord> getForPatient(Long patientId, Doctor doctor, String ipAddress) {
        doctorService.requireAuthorizedPatient(doctor, patientId, ipAddress);
        return aiRepository.findByPatientIdOrderByCreatedAtDesc(patientId);
    }

    private record DeterministicAssessment(String riskLevel, String suggestion) {}

    private DeterministicAssessment buildDeterministicAnalysis(
            String type, Patient patient, List<MedicalRecord> records,
            List<Prescription> prescriptions, List<MedicalReport> reports, List<HealthReading> readings) {

        List<String> findings = new ArrayList<>();
        String risk = "LOW";

        // Allergy / Medication conflict check
        String allergies = patient.getAllergies() == null ? "" : patient.getAllergies().toLowerCase(Locale.ROOT);
        for (Prescription rx : prescriptions) {
            for (PrescriptionItem item : rx.getItems()) {
                String medName = (item.getMedicine().getGenericName() + " " + item.getMedicine().getBrandName()).toLowerCase(Locale.ROOT);
                if (allergies.contains("penicillin") && medName.contains("amoxicillin")) {
                    findings.add("CONFLICT ALERT: Prescribed Amoxicillin/beta-lactam while patient allergy notes Penicillin.");
                    risk = "HIGH";
                }
                if (item.getMedicine().getSafetyWarnings() != null && !item.getMedicine().getSafetyWarnings().isBlank()) {
                    findings.add("Medication note (" + item.getMedicine().getBrandName() + "): " + item.getMedicine().getSafetyWarnings());
                }
            }
        }

        // Vital reading anomaly detection
        long criticalReadings = readings.stream().filter(HealthReading::isCritical).count();
        if (criticalReadings > 0) {
            findings.add("Detected " + criticalReadings + " critical vital reading(s) in monitoring history; immediate physician review advised.");
            risk = "CRITICAL";
        } else if (!readings.isEmpty()) {
            HealthReading latest = readings.get(0);
            findings.add("Latest vitals: HR " + latest.getHeartRate() + " bpm, BP " + latest.getSystolicBp() + "/" + latest.getDiastolicBp()
                    + ", SpO2 " + latest.getSpo2() + "%, Temp " + latest.getTemperatureC() + " C.");
            if (latest.getSpo2() < 94 || latest.getSystolicBp() >= 150) {
                if ("LOW".equals(risk)) risk = "MODERATE";
            }
        }

        // Abnormal / critical diagnostic reports
        long abnormalReports = reports.stream()
                .filter(r -> "CRITICAL".equals(r.getAbnormalityFlag()) || "ABNORMAL".equals(r.getAbnormalityFlag()))
                .count();
        if (abnormalReports > 0) {
            findings.add(abnormalReports + " diagnostic report(s) flagged ABNORMAL/CRITICAL.");
            if (!"CRITICAL".equals(risk)) risk = "HIGH";
        }

        if ("HISTORY_SUMMARY".equals(type) || "REPORT_SUMMARY".equals(type)) {
            findings.add("Clinical record count: " + records.size() + " consultation(s), " + prescriptions.size()
                    + " prescription(s), " + reports.size() + " report(s).");
        }

        if (findings.isEmpty()) {
            findings.add("No immediate medication conflicts or abnormal vital shifts detected across available patient data.");
        }
        return new DeterministicAssessment(risk, String.join(" | ", findings));
    }

    private String buildDeidentifiedContext(
            Patient patient, List<MedicalRecord> records, List<Prescription> prescriptions,
            List<MedicalReport> reports, List<HealthReading> readings) {
        return "Patient UID: " + patient.getPatientUid()
                + "; Blood Group: " + patient.getBloodGroup()
                + "; Care Status: " + patient.getCareStatus()
                + "; Allergies: " + (patient.getAllergies() != null ? patient.getAllergies() : "None")
                + "; Chronic Conditions: " + (patient.getChronicConditions() != null ? patient.getChronicConditions() : "None")
                + "; Consultations: " + records.size()
                + "; Prescriptions: " + prescriptions.size()
                + "; Reports: " + reports.size()
                + "; Health Readings: " + readings.size();
    }
}
