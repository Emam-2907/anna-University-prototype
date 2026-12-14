package com.medcore.dhms.service;

import com.medcore.dhms.dto.Phase2Dtos.EmergencyDispatchRequest;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class EmergencyDispatchService {

    private final EmergencyAssignmentRepository assignmentRepository;
    private final EmergencyCaseRepository caseRepository;
    private final DoctorRepository doctorRepository;
    private final HospitalBedRepository bedRepository;
    private final NurseRepository nurseRepository;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public EmergencyDispatchService(
            EmergencyAssignmentRepository assignmentRepository,
            EmergencyCaseRepository caseRepository,
            DoctorRepository doctorRepository,
            HospitalBedRepository bedRepository,
            NurseRepository nurseRepository,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.assignmentRepository = assignmentRepository;
        this.caseRepository = caseRepository;
        this.doctorRepository = doctorRepository;
        this.bedRepository = bedRepository;
        this.nurseRepository = nurseRepository;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public EmergencyAssignment coordinateResponse(EmergencyDispatchRequest req, User actor, String ipAddress) {
        EmergencyCase ec = caseRepository.findById(req.emergencyCaseId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_CASE_NOT_FOUND", "Emergency case not found"));

        EmergencyAssignment assignment = assignmentRepository
                .findTopByEmergencyCaseIdOrderByAssignedAtDesc(ec.getId())
                .orElseGet(EmergencyAssignment::new);

        assignment.setEmergencyCase(ec);
        assignment.setAmbulanceUnit(req.ambulanceUnit());
        assignment.setAmbulanceEtaMinutes(req.ambulanceEtaMinutes());
        assignment.setDispatchStatus(req.dispatchStatus());
        assignment.setEscalationLevel(req.escalationLevel());
        assignment.setResponseNotes(req.responseNotes());
        if ("ARRIVED_ER".equals(req.dispatchStatus()) || "HANDOFF_COMPLETE".equals(req.dispatchStatus())) {
            assignment.setArrivedAt(Instant.now());
        }

        if (req.doctorId() != null) {
            Doctor doc = doctorRepository.findById(req.doctorId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Doctor not found"));
            assignment.setDoctor(doc);
            ec.setAssignedDoctor(doc);
            caseRepository.save(ec);
        } else if (ec.getAssignedDoctor() != null) {
            assignment.setDoctor(ec.getAssignedDoctor());
        }

        if (req.bedId() != null) {
            HospitalBed bed = bedRepository.findByIdForUpdate(req.bedId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_BED_NOT_FOUND", "Emergency bed not found"));
            HospitalBed previousBed = assignment.getBed();
            if (!"AVAILABLE".equals(bed.getStatus())
                    && (previousBed == null || !previousBed.getId().equals(bed.getId()))) {
                throw new ApiException(HttpStatus.CONFLICT, "ERR_BED_OCCUPIED", "Bed " + bed.getBedCode() + " is already occupied/reserved");
            }
            if (previousBed != null && !previousBed.getId().equals(bed.getId()) && "RESERVED".equals(previousBed.getStatus())) {
                previousBed.setStatus("AVAILABLE");
                bedRepository.save(previousBed);
            }
            bed.setStatus("RESERVED");
            bedRepository.save(bed);
            assignment.setBed(bed);
        }

        assignment = assignmentRepository.save(assignment);

        // Escalation notifications to responsible emergency team (doctors & on-duty nurses)
        if ("L3_CRITICAL_ESCALATION".equals(req.escalationLevel()) || "L2_URGENT".equals(req.escalationLevel())) {
            String title = "[" + req.escalationLevel() + "] Emergency Escalation: " + ec.getCaseCode();
            String msg = "Patient: " + ec.getPatientName() + " | Ambulance: " + (req.ambulanceUnit() != null ? req.ambulanceUnit() : "Walk-in")
                    + " | Dispatch: " + req.dispatchStatus();
            doctorRepository.findByEmergencyDutyTrue().forEach(d ->
                    notificationService.notifyUser(d.getUser(), "EMERGENCY", "CRITICAL", title, msg, "EMERGENCY", ec.getId()));
            nurseRepository.findAllByOrderByNurseCodeAsc().stream()
                    .filter(n -> "ON_DUTY".equals(n.getShiftStatus()))
                    .forEach(n -> notificationService.notifyUser(n.getUser(), "EMERGENCY", "CRITICAL", title, msg, "EMERGENCY", ec.getId()));
        }

        auditLogService.record(actor, "EMERGENCY_DISPATCH_UPDATED", "EMERGENCY_ASSIGNMENT", ec.getCaseCode(),
                "Dispatch=" + req.dispatchStatus() + " escalation=" + req.escalationLevel(), ipAddress);

        return assignment;
    }

    @Transactional(readOnly = true)
    public List<EmergencyAssignment> listDispatches() {
        return assignmentRepository.findAllByOrderByAssignedAtDesc();
    }
}
