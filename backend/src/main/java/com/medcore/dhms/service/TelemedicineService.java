package com.medcore.dhms.service;

import com.medcore.dhms.dto.Phase2Dtos.CompleteTelemedicineRequest;
import com.medcore.dhms.dto.Phase2Dtos.CreateTelemedicineRequest;
import com.medcore.dhms.dto.Phase2Dtos.WebRtcSignalRequest;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.integration.WebRtcTurnIntegrationService;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class TelemedicineService {

    private final TelemedicineSessionRepository sessionRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final WebRtcTurnIntegrationService rtcConfigService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public TelemedicineService(
            TelemedicineSessionRepository sessionRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            AppointmentRepository appointmentRepository,
            WebRtcTurnIntegrationService rtcConfigService,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.sessionRepository = sessionRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.rtcConfigService = rtcConfigService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public TelemedicineSession scheduleSession(CreateTelemedicineRequest req, User actor, Patient actingPatient, String ipAddress) {
        Patient patient = actingPatient != null
                ? actingPatient
                : patientRepository.findById(req.patientId() != null ? req.patientId() : -1L)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));
        Doctor doctor = doctorRepository.findById(req.doctorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Doctor not found"));

        TelemedicineSession s = new TelemedicineSession();
        s.setSessionCode("TEL-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        s.setPatient(patient);
        s.setDoctor(doctor);
        s.setScheduledAt(req.scheduledAt());
        s.setStatus("SCHEDULED");
        s.setMeetingMode("WEBRTC_P2P");
        if (req.appointmentId() != null) {
            appointmentRepository.findById(req.appointmentId()).ifPresent(s::setAppointment);
        }
        s = sessionRepository.save(s);

        notificationService.notifyUser(doctor.getUser(), "TELEMEDICINE", "INFO",
                "Telemedicine Video Session Scheduled",
                "Video consultation " + s.getSessionCode() + " with " + patient.getUser().getFullName(),
                "TELEMEDICINE", s.getId());
        notificationService.notifyUser(patient.getUser(), "TELEMEDICINE", "INFO",
                "Online Consultation Scheduled",
                "Video consultation " + s.getSessionCode() + " with Dr. " + doctor.getUser().getFullName(),
                "TELEMEDICINE", s.getId());

        auditLogService.record(actor, "TELEMEDICINE_SCHEDULED", "TELEMEDICINE", s.getSessionCode(),
                "Patient=" + patient.getPatientUid() + " doctor=" + doctor.getDoctorCode(), ipAddress);
        return s;
    }

    @Transactional
    public TelemedicineSession updateSignal(Long sessionId, WebRtcSignalRequest req, User actor, String ipAddress) {
        TelemedicineSession s = requireParticipantSession(sessionId, actor);
        if (req.offerSdp() != null) {
            s.setDoctorOfferSdp(req.offerSdp());
            if ("SCHEDULED".equals(s.getStatus()) || "WAITING_ROOM".equals(s.getStatus())) {
                s.setStatus("IN_CALL");
                s.setStartedAt(Instant.now());
            }
        }
        if (req.answerSdp() != null) {
            s.setPatientAnswerSdp(req.answerSdp());
            s.setStatus("IN_CALL");
            if (s.getStartedAt() == null) s.setStartedAt(Instant.now());
        }
        if (req.iceCandidatesJson() != null) {
            s.setIceCandidatesJson(req.iceCandidatesJson());
        }
        if (req.status() != null && !req.status().isBlank()) {
            s.setStatus(req.status());
        }
        s = sessionRepository.save(s);
        auditLogService.record(actor, "TELEMEDICINE_SIGNAL", "TELEMEDICINE", s.getSessionCode(),
                "Updated WebRTC signaling state=" + s.getStatus(), ipAddress);
        return s;
    }

    @Transactional
    public TelemedicineSession completeSession(Long sessionId, CompleteTelemedicineRequest req, Doctor doctor, String ipAddress) {
        TelemedicineSession s = requireParticipantSession(sessionId, doctor.getUser());
        s.setConsultationNotes(req.consultationNotes().trim());
        s.setFollowUpAt(req.followUpAt());
        s.setStatus("COMPLETED");
        s.setEndedAt(Instant.now());
        s = sessionRepository.save(s);

        if (req.followUpAt() != null) {
            Appointment followUp = new Appointment();
            followUp.setAppointmentCode("APT-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
            followUp.setPatient(s.getPatient());
            followUp.setDoctor(doctor);
            followUp.setScheduledAt(req.followUpAt());
            followUp.setDepartment(doctor.getDepartment());
            followUp.setReason("Telemedicine Follow-up (" + s.getSessionCode() + ")");
            followUp.setPriorityLevel("FOLLOW_UP");
            followUp.setStatus("SCHEDULED");
            appointmentRepository.save(followUp);
        }

        notificationService.notifyUser(s.getPatient().getUser(), "TELEMEDICINE", "INFO",
                "Telemedicine Consultation Completed",
                "Dr. " + doctor.getUser().getFullName() + " added consultation notes for " + s.getSessionCode(),
                "TELEMEDICINE", s.getId());

        auditLogService.record(doctor.getUser(), "TELEMEDICINE_COMPLETED", "TELEMEDICINE", s.getSessionCode(),
                "Completed telemedicine session", ipAddress);
        return s;
    }

    @Transactional(readOnly = true)
    public List<TelemedicineSession> getMySessions(User user) {
        if ("ROLE_PATIENT".equals(user.getRole().getName())) {
            Patient p = patientRepository.findByUserId(user.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Patient profile missing"));
            return sessionRepository.findByPatientIdOrderByScheduledAtDesc(p.getId());
        }
        Doctor d = doctorRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Doctor profile missing"));
        return sessionRepository.findByDoctorIdOrderByScheduledAtDesc(d.getId());
    }

    @Transactional(readOnly = true)
    public TelemedicineSession getSessionForParticipant(Long sessionId, User user) {
        return requireParticipantSession(sessionId, user);
    }

    public Map<String, Object> getRtcConfiguration() {
        return Map.of(
                "iceServers", rtcConfigService.getIceServers(),
                "status", rtcConfigService.getStatus()
        );
    }

    private TelemedicineSession requireParticipantSession(Long sessionId, User actor) {
        TelemedicineSession s = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Telemedicine session not found"));
        boolean isPatient = s.getPatient().getUser().getId().equals(actor.getId());
        boolean isDoctor = s.getDoctor().getUser().getId().equals(actor.getId());
        if (!isPatient && !isDoctor) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Only session participants can access this consultation");
        }
        return s;
    }
}
