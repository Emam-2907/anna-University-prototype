package com.medcore.dhms.service;

import com.medcore.dhms.dto.Phase2Dtos.*;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Year;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class NurseService {

    private final NurseRepository nurseRepository;
    private final NurseAssignmentRepository assignmentRepository;
    private final MedicationAdministrationRepository marRepository;
    private final PatientRepository patientRepository;
    private final MedicineRepository medicineRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final EmergencyCaseRepository emergencyCaseRepository;
    private final HealthMonitoringService monitoringService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public NurseService(
            NurseRepository nurseRepository,
            NurseAssignmentRepository assignmentRepository,
            MedicationAdministrationRepository marRepository,
            PatientRepository patientRepository,
            MedicineRepository medicineRepository,
            PrescriptionRepository prescriptionRepository,
            EmergencyCaseRepository emergencyCaseRepository,
            HealthMonitoringService monitoringService,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.nurseRepository = nurseRepository;
        this.assignmentRepository = assignmentRepository;
        this.marRepository = marRepository;
        this.patientRepository = patientRepository;
        this.medicineRepository = medicineRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.emergencyCaseRepository = emergencyCaseRepository;
        this.monitoringService = monitoringService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboard(Nurse nurse) {
        List<NurseAssignment> assignments = assignmentRepository.findByNurseIdAndActiveTrueOrderByAssignedAtDesc(nurse.getId());
        java.util.Set<Long> assignedPatientIds = assignments.stream()
                .map(a -> a.getPatient().getId())
                .collect(java.util.stream.Collectors.toSet());
        List<MonitoringAlert> assignedAlerts = monitoringService.getOpenAlerts().stream()
                .filter(al -> assignedPatientIds.contains(al.getPatient().getId()))
                .toList();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("profile", Map.of(
                "nurseId", nurse.getId(),
                "nurseCode", nurse.getNurseCode(),
                "fullName", nurse.getUser().getFullName(),
                "department", nurse.getDepartment(),
                "wardAssigned", nurse.getWardAssigned(),
                "shiftStatus", nurse.getShiftStatus()
        ));
        data.put("assignments", assignments);
        data.put("marHistory", marRepository.findByNurseIdOrderByAdministeredAtDesc(nurse.getId()));
        data.put("openAlerts", assignedAlerts);
        data.put("emergencyCases", emergencyCaseRepository.findAllByOrderByPriorityScoreDescRegisteredAtDesc());
        data.put("notifications", notificationService.getForUser(nurse.getUser().getId()));
        return data;
    }

    @Transactional
    public Nurse updateShift(Nurse nurse, NurseShiftRequest req, String ipAddress) {
        nurse.setShiftStatus(req.shiftStatus());
        nurse = nurseRepository.save(nurse);
        auditLogService.record(nurse.getUser(), "NURSE_SHIFT_UPDATED", "NURSE", nurse.getNurseCode(),
                "Shift=" + req.shiftStatus(), ipAddress);
        return nurse;
    }

    @Transactional
    public NurseAssignment assignNurseToPatient(AssignNurseRequest req, User actor, String ipAddress) {
        Nurse nurse = nurseRepository.findById(req.nurseId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Nurse not found"));
        Patient patient = patientRepository.findById(req.patientId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));

        NurseAssignment na = assignmentRepository.findByNurseIdAndActiveTrueOrderByAssignedAtDesc(nurse.getId()).stream()
                .filter(existing -> existing.getPatient().getId().equals(patient.getId()))
                .findFirst()
                .orElseGet(NurseAssignment::new);
        na.setNurse(nurse);
        na.setPatient(patient);
        na.setCareSchedule(req.careSchedule().trim());
        na.setDoctorInstructions(req.doctorInstructions());
        na.setActive(true);
        na = assignmentRepository.save(na);

        notificationService.notifyUser(nurse.getUser(), "NURSING", "INFO",
                "New Patient Care Assignment",
                "Assigned to " + patient.getUser().getFullName() + " (" + patient.getPatientUid() + ") – " + req.careSchedule(),
                "NURSE_ASSIGNMENT", na.getId());

        auditLogService.record(actor, "NURSE_ASSIGNED", "NURSE_ASSIGNMENT", String.valueOf(na.getId()),
                "Nurse=" + nurse.getNurseCode() + " patient=" + patient.getPatientUid(), ipAddress);
        return na;
    }

    @Transactional
    public HealthReading recordVitalsAsNurse(Nurse nurse, RecordVitalsRequest req, String ipAddress) {
        requireAssignedPatient(nurse, req.patientId());
        return monitoringService.recordClinicalVitals(req, nurse.getUser(), "MANUAL_CLINICAL", ipAddress);
    }

    @Transactional
    public MedicationAdministration recordMedicationAdministration(Nurse nurse, RecordMarRequest req, String ipAddress) {
        Patient patient = requireAssignedPatient(nurse, req.patientId());
        Medicine med = medicineRepository.findById(req.medicineId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_MEDICINE_NOT_FOUND", "Medicine not found"));

        if (req.prescriptionId() != null) {
            Prescription rx = prescriptionRepository.findById(req.prescriptionId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Prescription not found"));
            if (!rx.getPatient().getId().equals(patient.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_MISMATCH", "Prescription does not belong to patient");
            }
        }

        MedicationAdministration mar = new MedicationAdministration();
        mar.setMarCode("MAR-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        mar.setPatient(patient);
        mar.setNurse(nurse);
        mar.setPrescriptionId(req.prescriptionId());
        mar.setMedicine(med);
        mar.setDosageGiven(req.dosageGiven().trim());
        mar.setRoute(req.route());
        mar.setStatus(req.status());
        mar.setClinicalNotes(req.clinicalNotes());
        mar = marRepository.save(mar);

        auditLogService.record(nurse.getUser(), "MAR_RECORDED", "PATIENT", patient.getPatientUid(),
                "MAR=" + mar.getMarCode() + " med=" + med.getBrandName() + " status=" + req.status(), ipAddress);
        return mar;
    }

    @Transactional
    public Patient updatePatientCondition(Nurse nurse, Long patientId, NurseConditionUpdateRequest req, String ipAddress) {
        Patient patient = requireAssignedPatient(nurse, patientId);
        patient.setCareStatus(req.careStatus());
        patient = patientRepository.save(patient);

        if (patient.getAssignedDoctor() != null) {
            notificationService.notifyUser(patient.getAssignedDoctor().getUser(), "NURSING",
                    "CRITICAL".equals(req.careStatus()) ? "CRITICAL" : "INFO",
                    "Nurse Condition Update: " + patient.getUser().getFullName(),
                    "Status=" + req.careStatus() + " | " + req.notes(),
                    "PATIENT", patient.getId());
        }

        auditLogService.record(nurse.getUser(), "NURSE_CONDITION_UPDATE", "PATIENT", patient.getPatientUid(),
                "Status=" + req.careStatus() + " notes=" + req.notes(), ipAddress);
        return patient;
    }

    private Patient requireAssignedPatient(Nurse nurse, Long patientId) {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));
        if (!assignmentRepository.existsByNurseIdAndPatientIdAndActiveTrue(nurse.getId(), patientId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_NURSE_NOT_ASSIGNED",
                    "Nurse can only record clinical care for assigned patients");
        }
        return patient;
    }
}
