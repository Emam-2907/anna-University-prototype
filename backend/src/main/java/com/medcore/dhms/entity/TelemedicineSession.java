package com.medcore.dhms.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "telemedicine_sessions")
public class TelemedicineSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_code", nullable = false, unique = true, length = 32)
    private String sessionCode;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "appointment_id")
    private Appointment appointment;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "doctor_id", nullable = false)
    private Doctor doctor;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Column(nullable = false, length = 20)
    private String status = "SCHEDULED";

    @Column(name = "meeting_mode", nullable = false, length = 30)
    private String meetingMode = "WEBRTC_P2P";

    @Column(name = "doctor_offer_sdp", columnDefinition = "TEXT")
    private String doctorOfferSdp;

    @Column(name = "patient_answer_sdp", columnDefinition = "TEXT")
    private String patientAnswerSdp;

    @Column(name = "ice_candidates_json", columnDefinition = "TEXT")
    private String iceCandidatesJson;

    @Column(name = "doctor_ice_candidates_json", columnDefinition = "TEXT")
    private String doctorIceCandidatesJson;

    @Column(name = "patient_ice_candidates_json", columnDefinition = "TEXT")
    private String patientIceCandidatesJson;

    @Column(name = "consultation_notes", columnDefinition = "TEXT")
    private String consultationNotes;

    @Column(name = "follow_up_at")
    private Instant followUpAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public String getSessionCode() { return sessionCode; }
    public void setSessionCode(String sessionCode) { this.sessionCode = sessionCode; }
    public Appointment getAppointment() { return appointment; }
    public void setAppointment(Appointment appointment) { this.appointment = appointment; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public Doctor getDoctor() { return doctor; }
    public void setDoctor(Doctor doctor) { this.doctor = doctor; }
    public Instant getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(Instant scheduledAt) { this.scheduledAt = scheduledAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMeetingMode() { return meetingMode; }
    public void setMeetingMode(String meetingMode) { this.meetingMode = meetingMode; }
    public String getDoctorOfferSdp() { return doctorOfferSdp; }
    public void setDoctorOfferSdp(String doctorOfferSdp) { this.doctorOfferSdp = doctorOfferSdp; }
    public String getPatientAnswerSdp() { return patientAnswerSdp; }
    public void setPatientAnswerSdp(String patientAnswerSdp) { this.patientAnswerSdp = patientAnswerSdp; }
    public String getIceCandidatesJson() { return iceCandidatesJson; }
    public void setIceCandidatesJson(String iceCandidatesJson) { this.iceCandidatesJson = iceCandidatesJson; }
    public String getDoctorIceCandidatesJson() { return doctorIceCandidatesJson; }
    public void setDoctorIceCandidatesJson(String doctorIceCandidatesJson) { this.doctorIceCandidatesJson = doctorIceCandidatesJson; }
    public String getPatientIceCandidatesJson() { return patientIceCandidatesJson; }
    public void setPatientIceCandidatesJson(String patientIceCandidatesJson) { this.patientIceCandidatesJson = patientIceCandidatesJson; }
    public String getConsultationNotes() { return consultationNotes; }
    public void setConsultationNotes(String consultationNotes) { this.consultationNotes = consultationNotes; }
    public Instant getFollowUpAt() { return followUpAt; }
    public void setFollowUpAt(Instant followUpAt) { this.followUpAt = followUpAt; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getEndedAt() { return endedAt; }
    public void setEndedAt(Instant endedAt) { this.endedAt = endedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
