package com.medcore.dhms.service;

import com.medcore.dhms.dto.EmergencyDtos.*;
import com.medcore.dhms.dto.PatientDtos.DoctorSummaryView;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.integration.CppTriageBridgeService;
import com.medcore.dhms.integration.SmsWebhookIntegrationService;
import com.medcore.dhms.repository.DoctorRepository;
import com.medcore.dhms.repository.EmergencyAssignmentRepository;
import com.medcore.dhms.repository.EmergencyCaseRepository;
import com.medcore.dhms.repository.HospitalBedRepository;
import com.medcore.dhms.repository.PatientRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class EmergencyService {

    private final EmergencyCaseRepository emergencyCaseRepository;
    private final EmergencyAssignmentRepository assignmentRepository;
    private final HospitalBedRepository bedRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final CppTriageBridgeService cppTriageBridge;
    private final SmsWebhookIntegrationService smsIntegration;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final PatientService patientService;

    public EmergencyService(
            EmergencyCaseRepository emergencyCaseRepository,
            EmergencyAssignmentRepository assignmentRepository,
            HospitalBedRepository bedRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            CppTriageBridgeService cppTriageBridge,
            SmsWebhookIntegrationService smsIntegration,
            NotificationService notificationService,
            AuditLogService auditLogService,
            PatientService patientService) {
        this.emergencyCaseRepository = emergencyCaseRepository;
        this.assignmentRepository = assignmentRepository;
        this.bedRepository = bedRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.cppTriageBridge = cppTriageBridge;
        this.smsIntegration = smsIntegration;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.patientService = patientService;
    }

    @Transactional
    public EmergencyCaseView registerEmergency(RegisterEmergencyRequest req, User actor, String ipAddress) {
        Patient linkedPatient = null;
        if (req.patientId() != null) {
            linkedPatient = patientRepository.findById(req.patientId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Linked patient not found"));
        }

        int hr = req.heartRate() != null ? req.heartRate() : 85;
        int sbp = req.systolicBp() != null ? req.systolicBp() : 120;
        int spo2 = req.spo2() != null ? req.spo2() : 98;
        double tempC = req.temperatureC() != null ? req.temperatureC().doubleValue() : 37.0;

        // Advisory priority scoring (C++17 native engine when built, deterministic fallback otherwise)
        CppTriageBridgeService.TriageScoringResult triage = cppTriageBridge.evaluateTriage(
                hr, sbp, spo2, tempC, req.age(),
                req.consciousnessLevel(), req.chestPain(), req.severeBleeding(), req.respiratoryDistress()
        );

        Doctor assignedDoctor = selectDoctor(req.preferredDoctorId());

        EmergencyCase ec = new EmergencyCase();
        ec.setCaseCode("EMG-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        ec.setPatient(linkedPatient);
        ec.setPatientName(req.patientName().trim());
        ec.setContactPhone(req.contactPhone().trim());
        ec.setAge(req.age());
        ec.setBloodGroup(req.bloodGroup() != null ? req.bloodGroup() : "UNKNOWN");
        ec.setSymptoms(req.symptoms().trim());
        ec.setHeartRate(req.heartRate());
        ec.setSystolicBp(req.systolicBp());
        ec.setSpo2(req.spo2());
        ec.setTemperatureC(req.temperatureC());
        ec.setConsciousnessLevel(req.consciousnessLevel());
        ec.setPriorityScore(triage.priorityScore());
        ec.setSeverityLevel(triage.severityLevel());
        ec.setPriorityEngineSource(triage.engineSource());
        ec.setAssignedDoctor(assignedDoctor);
        ec.setStatus(assignedDoctor != null ? "TRIAGED" : "REGISTERED");
        ec.setRegisteredByUserId(actor.getId());
        final EmergencyCase savedCase = emergencyCaseRepository.save(ec);

        // Notify assigned doctor & all emergency-duty doctors on critical/high cases
        String alertTitle = "[" + savedCase.getSeverityLevel() + "] Emergency Case " + savedCase.getCaseCode();
        String alertMsg = savedCase.getPatientName() + " (Score " + savedCase.getPriorityScore() + "/100 - Advisory): "
                + savedCase.getSymptoms() + " | Clinician verification required.";
        String notifSeverity = ("CRITICAL".equals(savedCase.getSeverityLevel()) || "HIGH".equals(savedCase.getSeverityLevel()))
                ? "CRITICAL" : "WARNING";

        if (assignedDoctor != null) {
            notificationService.notifyUser(assignedDoctor.getUser(), "EMERGENCY", notifSeverity,
                    alertTitle, alertMsg, "EMERGENCY", savedCase.getId());
            if ("CRITICAL".equals(savedCase.getSeverityLevel())) {
                smsIntegration.dispatchEmergencyAlert(assignedDoctor.getUser().getPhone(), alertTitle + " - " + alertMsg);
            }
        }

        if ("CRITICAL".equals(savedCase.getSeverityLevel())) {
            doctorRepository.findByEmergencyDutyTrue().stream()
                    .filter(d -> assignedDoctor == null || !d.getId().equals(assignedDoctor.getId()))
                    .forEach(d -> notificationService.notifyUser(d.getUser(), "EMERGENCY", "CRITICAL",
                            alertTitle, alertMsg, "EMERGENCY", savedCase.getId()));
        }

        if (linkedPatient != null && ("CRITICAL".equals(savedCase.getSeverityLevel()) || "HIGH".equals(savedCase.getSeverityLevel()))) {
            linkedPatient.setCareStatus("CRITICAL");
            patientRepository.save(linkedPatient);
        }

        auditLogService.record(actor, "EMERGENCY_REGISTERED", "EMERGENCY_CASE", savedCase.getCaseCode(),
                "Severity=" + savedCase.getSeverityLevel() + " score=" + savedCase.getPriorityScore()
                        + " engine=" + savedCase.getPriorityEngineSource(), ipAddress);

        return toView(savedCase);
    }

    @Transactional(readOnly = true)
    public List<EmergencyCaseView> listCases() {
        return emergencyCaseRepository.findAllByOrderByPriorityScoreDescRegisteredAtDesc().stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<DoctorSummaryView> listEmergencyDoctors() {
        return doctorRepository.findAll().stream()
                .sorted(Comparator.comparing(Doctor::isEmergencyDuty).reversed()
                        .thenComparing(d -> "AVAILABLE".equals(d.getAvailabilityStatus()) ? 0 : 1))
                .map(patientService::toDoctorSummary)
                .toList();
    }

    @Transactional
    public EmergencyCaseView assignDoctor(Long caseId, AssignEmergencyDoctorRequest req, User actor, String ipAddress) {
        EmergencyCase ec = emergencyCaseRepository.findById(caseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_CASE_NOT_FOUND", "Emergency case not found"));
        Doctor doctor = doctorRepository.findById(req.doctorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Doctor not found"));

        ec.setAssignedDoctor(doctor);
        if ("REGISTERED".equals(ec.getStatus())) {
            ec.setStatus("TRIAGED");
        }
        ec = emergencyCaseRepository.save(ec);

        notificationService.notifyUser(doctor.getUser(), "EMERGENCY", "CRITICAL",
                "Assigned Emergency Case " + ec.getCaseCode(),
                "Patient: " + ec.getPatientName() + " (" + ec.getSeverityLevel() + "). Immediate review requested.",
                "EMERGENCY", ec.getId());

        auditLogService.record(actor, "EMERGENCY_DOCTOR_ASSIGNED", "EMERGENCY_CASE", ec.getCaseCode(),
                "Assigned doctor=" + doctor.getDoctorCode(), ipAddress);

        return toView(ec);
    }

    @Transactional
    public EmergencyCaseView updateCase(Long caseId, UpdateEmergencyCaseRequest req, User actor, String ipAddress) {
        EmergencyCase ec = emergencyCaseRepository.findById(caseId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_CASE_NOT_FOUND", "Emergency case not found"));

        ec.setStatus(req.status());
        if (req.clinicianOverrideSeverity() != null && !req.clinicianOverrideSeverity().isBlank()) {
            ec.setClinicianOverrideSeverity(req.clinicianOverrideSeverity());
            ec.setSeverityLevel(req.clinicianOverrideSeverity());
        }
        ec = emergencyCaseRepository.save(ec);

        if ("DISCHARGED".equals(req.status()) || "TRANSFERRED".equals(req.status())) {
            assignmentRepository.findTopByEmergencyCaseIdOrderByAssignedAtDesc(ec.getId()).ifPresent(assignment -> {
                if (assignment.getBed() != null && "RESERVED".equals(assignment.getBed().getStatus())) {
                    HospitalBed reservedBed = assignment.getBed();
                    reservedBed.setStatus("AVAILABLE");
                    bedRepository.save(reservedBed);
                }
            });
        }

        auditLogService.record(actor, "EMERGENCY_STATUS_UPDATED", "EMERGENCY_CASE", ec.getCaseCode(),
                "Status=" + req.status() + " overrideSeverity=" + ec.getClinicianOverrideSeverity(), ipAddress);

        return toView(ec);
    }

    private Doctor selectDoctor(Long preferredDoctorId) {
        if (preferredDoctorId != null) {
            return doctorRepository.findById(preferredDoctorId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Preferred doctor not found"));
        }
        List<String> activeStatuses = List.of("REGISTERED", "TRIAGED", "IN_TREATMENT");
        return doctorRepository.findByAvailabilityStatusNot("OFF_DUTY").stream()
                .min(Comparator
                        .comparingInt((Doctor d) -> d.isEmergencyDuty() ? 0 : 1)
                        .thenComparingInt(d -> "AVAILABLE".equals(d.getAvailabilityStatus()) ? 0 : 1)
                        .thenComparingLong(d -> emergencyCaseRepository.countByAssignedDoctorIdAndStatusIn(d.getId(), activeStatuses)))
                .orElse(null);
    }

    private EmergencyCaseView toView(EmergencyCase ec) {
        return new EmergencyCaseView(
                ec.getId(),
                ec.getCaseCode(),
                ec.getPatient() != null ? ec.getPatient().getId() : null,
                ec.getPatientName(),
                ec.getContactPhone(),
                ec.getAge(),
                ec.getBloodGroup(),
                ec.getSymptoms(),
                ec.getHeartRate(),
                ec.getSystolicBp(),
                ec.getSpo2(),
                ec.getTemperatureC(),
                ec.getConsciousnessLevel(),
                ec.getPriorityScore(),
                ec.getSeverityLevel(),
                ec.getPriorityEngineSource(),
                ec.getClinicianOverrideSeverity(),
                ec.getAssignedDoctor() != null ? ec.getAssignedDoctor().getId() : null,
                ec.getAssignedDoctor() != null ? ec.getAssignedDoctor().getUser().getFullName() : null,
                ec.getStatus(),
                ec.getRegisteredAt()
        );
    }
}
