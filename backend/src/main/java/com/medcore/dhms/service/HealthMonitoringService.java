package com.medcore.dhms.service;

import com.medcore.dhms.dto.Phase2Dtos.DeviceVitalsIngestRequest;
import com.medcore.dhms.dto.Phase2Dtos.RecordVitalsRequest;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.integration.WearableDeviceIntegrationService;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class HealthMonitoringService {

    private final HealthReadingRepository readingRepository;
    private final MonitoringAlertRepository alertRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NurseRepository nurseRepository;
    private final NurseAssignmentRepository nurseAssignmentRepository;
    private final DoctorService doctorService;
    private final WearableDeviceIntegrationService deviceIntegration;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public HealthMonitoringService(
            HealthReadingRepository readingRepository,
            MonitoringAlertRepository alertRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            NurseRepository nurseRepository,
            NurseAssignmentRepository nurseAssignmentRepository,
            DoctorService doctorService,
            WearableDeviceIntegrationService deviceIntegration,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.readingRepository = readingRepository;
        this.alertRepository = alertRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.nurseRepository = nurseRepository;
        this.nurseAssignmentRepository = nurseAssignmentRepository;
        this.doctorService = doctorService;
        this.deviceIntegration = deviceIntegration;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public HealthReading recordClinicalVitals(RecordVitalsRequest req, User actor, String sourceType, String ipAddress) {
        Patient patient = requireAuthorizedClinicalAccess(req.patientId(), actor, ipAddress);

        HealthReading reading = new HealthReading();
        reading.setPatient(patient);
        reading.setRecordedByUserId(actor.getId());
        reading.setSourceType(sourceType);
        reading.setHeartRate(req.heartRate());
        reading.setSystolicBp(req.systolicBp());
        reading.setDiastolicBp(req.diastolicBp());
        reading.setSpo2(req.spo2());
        reading.setTemperatureC(req.temperatureC());
        reading.setRespiratoryRate(req.respiratoryRate());
        reading.setNotes(req.notes());
        reading.setRecordedAt(Instant.now());

        List<ThresholdViolation> violations = evaluateThresholds(req.heartRate(), req.systolicBp(), req.spo2(), req.temperatureC());
        boolean hasCritical = violations.stream().anyMatch(v -> "CRITICAL".equals(v.severity()));
        reading.setCritical(hasCritical);
        reading = readingRepository.save(reading);

        dispatchAlerts(patient, reading, violations);

        auditLogService.record(actor, "HEALTH_VITALS_RECORDED", "PATIENT", patient.getPatientUid(),
                "HR=" + req.heartRate() + " BP=" + req.systolicBp() + "/" + req.diastolicBp()
                        + " SpO2=" + req.spo2() + "% Temp=" + req.temperatureC() + " critical=" + hasCritical, ipAddress);
        return reading;
    }

    @Transactional
    public HealthReading ingestWearableReading(String deviceKey, DeviceVitalsIngestRequest req, String ipAddress) {
        if (!deviceIntegration.getStatus().configured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "ERR_DEVICE_NOT_CONFIGURED",
                    "External device ingestion requires DHMS_DEVICE_API_KEY configuration");
        }
        if (!deviceIntegration.isValidDeviceKey(deviceKey)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ERR_INVALID_DEVICE_KEY", "Invalid device API key");
        }
        Patient patient = patientRepository.findByPatientUid(req.patientUid())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient UID not found"));

        HealthReading reading = new HealthReading();
        reading.setPatient(patient);
        reading.setSourceType("WEARABLE_DEVICE");
        reading.setDeviceIdentifier(req.deviceIdentifier());
        reading.setHeartRate(req.heartRate());
        reading.setSystolicBp(req.systolicBp());
        reading.setDiastolicBp(req.diastolicBp());
        reading.setSpo2(req.spo2());
        reading.setTemperatureC(req.temperatureC());
        reading.setRespiratoryRate(req.respiratoryRate());
        reading.setNotes(req.notes());

        List<ThresholdViolation> violations = evaluateThresholds(req.heartRate(), req.systolicBp(), req.spo2(), req.temperatureC());
        boolean hasCritical = violations.stream().anyMatch(v -> "CRITICAL".equals(v.severity()));
        reading.setCritical(hasCritical);
        reading = readingRepository.save(reading);

        dispatchAlerts(patient, reading, violations);
        auditLogService.record(null, "DEVICE_VITALS_INGESTED", "PATIENT", patient.getPatientUid(),
                "Device=" + req.deviceIdentifier() + " critical=" + hasCritical, ipAddress);
        return reading;
    }

    @Transactional(readOnly = true)
    public List<HealthReading> getPatientReadings(Long patientId) {
        return readingRepository.findByPatientIdOrderByRecordedAtDesc(patientId);
    }

    @Transactional(readOnly = true)
    public List<HealthReading> getAuthorizedPatientReadings(Long patientId, User actor, String ipAddress) {
        requireAuthorizedClinicalAccess(patientId, actor, ipAddress);
        return readingRepository.findByPatientIdOrderByRecordedAtDesc(patientId);
    }

    @Transactional(readOnly = true)
    public List<MonitoringAlert> getPatientAlerts(Long patientId) {
        return alertRepository.findByPatientIdOrderByCreatedAtDesc(patientId);
    }

    @Transactional(readOnly = true)
    public List<MonitoringAlert> getOpenAlerts() {
        return alertRepository.findByAcknowledgedFalseOrderByCreatedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<MonitoringAlert> getOpenAlertsForActor(User actor) {
        List<MonitoringAlert> all = alertRepository.findByAcknowledgedFalseOrderByCreatedAtDesc();
        if (actor == null || actor.getRole() == null || "ROLE_ADMIN".equals(actor.getRole().getName())) {
            return all;
        }
        String role = actor.getRole().getName();
        if ("ROLE_DOCTOR".equals(role)) {
            Doctor doc = doctorRepository.findByUserId(actor.getId()).orElse(null);
            if (doc == null) return List.of();
            return all.stream()
                    .filter(al -> doctorService.isDoctorAuthorizedForPatient(doc, al.getPatient()))
                    .toList();
        }
        if ("ROLE_NURSE".equals(role)) {
            Nurse nurse = nurseRepository.findByUserId(actor.getId()).orElse(null);
            if (nurse == null) return List.of();
            return all.stream()
                    .filter(al -> nurseAssignmentRepository.existsByNurseIdAndPatientIdAndActiveTrue(nurse.getId(), al.getPatient().getId()))
                    .toList();
        }
        return List.of();
    }

    @Transactional
    public MonitoringAlert acknowledgeAlert(Long alertId, User actor, String ipAddress) {
        MonitoringAlert alert = alertRepository.findById(alertId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Monitoring alert not found"));
        requireAuthorizedClinicalAccess(alert.getPatient().getId(), actor, ipAddress);
        alert.setAcknowledged(true);
        alert.setAcknowledgedByUserId(actor.getId());
        alert.setAcknowledgedAt(Instant.now());
        alert = alertRepository.save(alert);

        auditLogService.record(actor, "MONITORING_ALERT_ACK", "MONITORING_ALERT", String.valueOf(alertId),
                "Acknowledged alert for patient=" + alert.getPatient().getPatientUid(), ipAddress);
        return alert;
    }

    private Patient requireAuthorizedClinicalAccess(Long patientId, User actor, String ipAddress) {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));
        if (actor == null || actor.getRole() == null || "ROLE_ADMIN".equals(actor.getRole().getName())) {
            return patient;
        }
        String role = actor.getRole().getName();
        if ("ROLE_DOCTOR".equals(role)) {
            Doctor doc = doctorRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Doctor profile required"));
            return doctorService.requireAuthorizedPatient(doc, patientId, ipAddress);
        }
        if ("ROLE_NURSE".equals(role)) {
            Nurse nurse = nurseRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Nurse profile required"));
            if (!nurseAssignmentRepository.existsByNurseIdAndPatientIdAndActiveTrue(nurse.getId(), patientId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ERR_NURSE_NOT_ASSIGNED", "Nurse is not assigned to this patient");
            }
            return patient;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Clinical access denied");
    }

    private record ThresholdViolation(String severity, String parameter, String observed, String rule, String message) {}

    private List<ThresholdViolation> evaluateThresholds(int hr, int sbp, int spo2, BigDecimal temp) {
        List<ThresholdViolation> list = new ArrayList<>();
        if (spo2 < 90) {
            list.add(new ThresholdViolation("CRITICAL", "SpO2", spo2 + "%", "SpO2 < 90%", "Critical hypoxemia detected (" + spo2 + "%)"));
        } else if (spo2 < 94) {
            list.add(new ThresholdViolation("WARNING", "SpO2", spo2 + "%", "SpO2 < 94%", "Low oxygen saturation (" + spo2 + "%)"));
        }

        if (hr < 45 || hr > 135) {
            list.add(new ThresholdViolation("CRITICAL", "Heart Rate", hr + " bpm", "HR < 45 or > 135 bpm", "Critical heart rate (" + hr + " bpm)"));
        } else if (hr < 55 || hr > 115) {
            list.add(new ThresholdViolation("WARNING", "Heart Rate", hr + " bpm", "HR < 55 or > 115 bpm", "Abnormal heart rate (" + hr + " bpm)"));
        }

        if (sbp < 85 || sbp >= 185) {
            list.add(new ThresholdViolation("CRITICAL", "Systolic BP", sbp + " mmHg", "SBP < 85 or >= 185 mmHg", "Critical blood pressure (" + sbp + " mmHg)"));
        } else if (sbp >= 150 || sbp < 95) {
            list.add(new ThresholdViolation("WARNING", "Systolic BP", sbp + " mmHg", "SBP < 95 or >= 150 mmHg", "Abnormal systolic BP (" + sbp + " mmHg)"));
        }

        double t = temp.doubleValue();
        if (t >= 39.8 || t <= 35.0) {
            list.add(new ThresholdViolation("CRITICAL", "Temperature", t + " C", "Temp >= 39.8 or <= 35.0 C", "Critical body temperature (" + t + " C)"));
        } else if (t >= 38.2) {
            list.add(new ThresholdViolation("WARNING", "Temperature", t + " C", "Temp >= 38.2 C", "Elevated fever (" + t + " C)"));
        }
        return list;
    }

    private void dispatchAlerts(Patient patient, HealthReading reading, List<ThresholdViolation> violations) {
        if (violations.isEmpty()) return;
        Doctor assignedDoctor = patient.getAssignedDoctor();
        for (ThresholdViolation v : violations) {
            MonitoringAlert alert = new MonitoringAlert();
            alert.setPatient(patient);
            alert.setReading(reading);
            alert.setSeverity(v.severity());
            alert.setParameterName(v.parameter());
            alert.setObservedValue(v.observed());
            alert.setThresholdRule(v.rule());
            alert.setMessage(v.message());
            alert.setNotifiedDoctorId(assignedDoctor != null ? assignedDoctor.getId() : null);
            alertRepository.save(alert);

            if (assignedDoctor != null) {
                notificationService.notifyUser(assignedDoctor.getUser(), "MONITORING", v.severity(),
                        "Vital Threshold Alert: " + patient.getUser().getFullName(),
                        v.message() + " (" + patient.getPatientUid() + ")", "MONITORING_ALERT", alert.getId());
            }
            nurseAssignmentRepository.findByPatientIdAndActiveTrue(patient.getId()).forEach(na ->
                    notificationService.notifyUser(na.getNurse().getUser(), "MONITORING", v.severity(),
                            "Assigned Patient Alert: " + patient.getUser().getFullName(),
                            v.message(), "MONITORING_ALERT", alert.getId()));
        }
        if (reading.isCritical()) {
            patient.setCareStatus("CRITICAL");
            patientRepository.save(patient);
        }
    }
}
