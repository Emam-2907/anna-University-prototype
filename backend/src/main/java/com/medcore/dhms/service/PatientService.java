package com.medcore.dhms.service;

import com.medcore.dhms.dto.PatientDtos.*;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.UUID;

@Service
public class PatientService {

    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final MedicalReportRepository medicalReportRepository;
    private final PatientConsentRepository consentRepository;
    private final BillingService billingService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public PatientService(
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            AppointmentRepository appointmentRepository,
            MedicalRecordRepository medicalRecordRepository,
            PrescriptionRepository prescriptionRepository,
            MedicalReportRepository medicalReportRepository,
            PatientConsentRepository consentRepository,
            BillingService billingService,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.appointmentRepository = appointmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.medicalReportRepository = medicalReportRepository;
        this.consentRepository = consentRepository;
        this.billingService = billingService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public PatientProfileView getProfile(Patient patient) {
        Doctor doc = patient.getAssignedDoctor();
        DoctorSummaryView docView = doc == null ? null : toDoctorSummary(doc);
        return new PatientProfileView(
                patient.getId(),
                patient.getPatientUid(),
                patient.getUser().getFullName(),
                patient.getUser().getEmail(),
                patient.getUser().getPhone(),
                patient.getDateOfBirth(),
                patient.getGender(),
                patient.getBloodGroup(),
                patient.getAddress(),
                patient.getEmergencyContactName(),
                patient.getEmergencyContactPhone(),
                patient.getAllergies(),
                patient.getChronicConditions(),
                patient.getCareStatus(),
                patient.isPrivacyConsentAccepted(),
                docView
        );
    }

    @Transactional
    public PatientProfileView updateProfile(Patient patient, UpdateProfileRequest req, String ipAddress) {
        patient.setAddress(req.address().trim());
        patient.setEmergencyContactName(req.emergencyContactName().trim());
        patient.setEmergencyContactPhone(req.emergencyContactPhone().trim());
        patient.setAllergies(req.allergies() == null || req.allergies().isBlank() ? null : req.allergies().trim());
        patient.setChronicConditions(req.chronicConditions() == null || req.chronicConditions().isBlank() ? null : req.chronicConditions().trim());
        patient = patientRepository.save(patient);
        auditLogService.record(patient.getUser(), "PATIENT_PROFILE_UPDATED", "PATIENT", patient.getPatientUid(),
                "Updated emergency contact and medical baseline info", ipAddress);
        return getProfile(patient);
    }

    @Transactional(readOnly = true)
    public List<DoctorSummaryView> listAvailableDoctors() {
        return doctorRepository.findAll().stream()
                .map(this::toDoctorSummary)
                .toList();
    }

    @Transactional
    public AppointmentView bookAppointment(Patient patient, BookAppointmentRequest req, String ipAddress) {
        Doctor doctor = doctorRepository.findById(req.doctorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Selected doctor not found"));

        if ("OFF_DUTY".equals(doctor.getAvailabilityStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_DOCTOR_OFF_DUTY", "Selected doctor is currently off duty");
        }

        Appointment appt = new Appointment();
        appt.setAppointmentCode("APT-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        appt.setPatient(patient);
        appt.setDoctor(doctor);
        appt.setScheduledAt(req.scheduledAt());
        appt.setDepartment(doctor.getDepartment());
        appt.setReason(req.reason().trim());
        appt.setPriorityLevel(req.priorityLevel() != null ? req.priorityLevel() : "NORMAL");
        appt.setStatus("SCHEDULED");
        appt = appointmentRepository.save(appt);

        if (patient.getAssignedDoctor() == null) {
            patient.setAssignedDoctor(doctor);
            patientRepository.save(patient);
        }

        // Grant clinical consent for booked doctor unless already explicitly configured
        if (consentRepository.findByPatientIdAndDoctorIdAndScope(patient.getId(), doctor.getId(), "FULL_CLINICAL_HISTORY").isEmpty()) {
            PatientConsent consent = new PatientConsent();
            consent.setPatient(patient);
            consent.setDoctor(doctor);
            consent.setScope("FULL_CLINICAL_HISTORY");
            consent.setGranted(true);
            consent.setNotes("Auto-granted on appointment booking " + appt.getAppointmentCode());
            consentRepository.save(consent);
        }

        // Transparent consultation invoice creation
        billingService.ensureConsultationInvoice(appt, doctor, patient.getUser(), ipAddress);

        notificationService.notifyUser(
                doctor.getUser(), "APPOINTMENT", "INFO",
                "New Appointment Scheduled",
                "Patient " + patient.getUser().getFullName() + " (" + patient.getPatientUid() + ") booked " + appt.getAppointmentCode(),
                "APPOINTMENT", appt.getId());

        notificationService.notifyUser(
                patient.getUser(), "APPOINTMENT", "INFO",
                "Appointment Confirmed",
                "Appointment " + appt.getAppointmentCode() + " with Dr. " + doctor.getUser().getFullName() + " confirmed.",
                "APPOINTMENT", appt.getId());

        auditLogService.record(patient.getUser(), "APPOINTMENT_BOOKED", "APPOINTMENT", appt.getAppointmentCode(),
                "Booked with doctor=" + doctor.getDoctorCode(), ipAddress);

        return toAppointmentView(appt);
    }

    @Transactional(readOnly = true)
    public List<AppointmentView> getAppointments(Patient patient) {
        return appointmentRepository.findByPatientIdOrderByScheduledAtDesc(patient.getId()).stream()
                .map(this::toAppointmentView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MedicalRecordView> getMedicalHistory(Patient patient) {
        return medicalRecordRepository.findByPatientIdOrderByVisitDateDesc(patient.getId()).stream()
                .map(this::toMedicalRecordView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PrescriptionView> getPrescriptions(Patient patient) {
        return prescriptionRepository.findByPatientIdOrderByPrescribedAtDesc(patient.getId()).stream()
                .map(this::toPrescriptionView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MedicalReportView> getMedicalReports(Patient patient) {
        return medicalReportRepository.findByPatientIdOrderByRecommendedAtDesc(patient.getId()).stream()
                .map(this::toMedicalReportView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ConsentView> getConsents(Patient patient) {
        return consentRepository.findByPatientId(patient.getId()).stream()
                .map(c -> new ConsentView(
                        c.getId(),
                        c.getDoctor().getId(),
                        c.getDoctor().getUser().getFullName(),
                        c.getDoctor().getSpecialization(),
                        c.getScope(),
                        c.isGranted(),
                        c.getGrantedAt(),
                        c.getRevokedAt(),
                        c.getNotes()
                ))
                .toList();
    }

    @Transactional
    public ConsentView updateConsent(Patient patient, UpdateConsentRequest req, String ipAddress) {
        Doctor doctor = doctorRepository.findById(req.doctorId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Doctor not found"));

        PatientConsent consent = consentRepository
                .findByPatientIdAndDoctorIdAndScope(patient.getId(), doctor.getId(), "FULL_CLINICAL_HISTORY")
                .orElseGet(() -> {
                    PatientConsent pc = new PatientConsent();
                    pc.setPatient(patient);
                    pc.setDoctor(doctor);
                    pc.setScope("FULL_CLINICAL_HISTORY");
                    return pc;
                });

        consent.setGranted(req.granted());
        if (req.granted()) {
            consent.setGrantedAt(Instant.now());
            consent.setRevokedAt(null);
        } else {
            consent.setRevokedAt(Instant.now());
        }
        consent.setNotes(req.notes());
        consent = consentRepository.save(consent);

        auditLogService.record(patient.getUser(), req.granted() ? "CONSENT_GRANTED" : "CONSENT_REVOKED",
                "PATIENT_CONSENT", doctor.getDoctorCode(),
                "Patient " + patient.getPatientUid() + " updated clinical consent for " + doctor.getDoctorCode(), ipAddress);

        return new ConsentView(
                consent.getId(),
                doctor.getId(),
                doctor.getUser().getFullName(),
                doctor.getSpecialization(),
                consent.getScope(),
                consent.isGranted(),
                consent.getGrantedAt(),
                consent.getRevokedAt(),
                consent.getNotes()
        );
    }

    public DoctorSummaryView toDoctorSummary(Doctor doc) {
        return new DoctorSummaryView(
                doc.getId(),
                doc.getDoctorCode(),
                doc.getUser().getFullName(),
                doc.getSpecialization(),
                doc.getDepartment(),
                doc.getQualification(),
                doc.getConsultationFee(),
                doc.getAvailabilityStatus(),
                doc.isEmergencyDuty()
        );
    }

    public AppointmentView toAppointmentView(Appointment a) {
        return new AppointmentView(
                a.getId(),
                a.getAppointmentCode(),
                a.getPatient().getId(),
                a.getPatient().getPatientUid(),
                a.getPatient().getUser().getFullName(),
                a.getDoctor().getId(),
                a.getDoctor().getUser().getFullName(),
                a.getDoctor().getSpecialization(),
                a.getDepartment(),
                a.getScheduledAt(),
                a.getReason(),
                a.getStatus(),
                a.getPriorityLevel(),
                a.getClinicalNotes()
        );
    }

    public MedicalRecordView toMedicalRecordView(MedicalRecord r) {
        return new MedicalRecordView(
                r.getId(),
                r.getRecordCode(),
                r.getVisitDate(),
                r.getDoctor().getUser().getFullName(),
                r.getDoctor().getDepartment(),
                r.getChiefComplaint(),
                r.getDiagnosis(),
                r.getTreatmentPlan(),
                r.getTreatmentProgress(),
                r.getVitalsSummary(),
                r.isClinicalAttentionRequired()
        );
    }

    public PrescriptionView toPrescriptionView(Prescription p) {
        List<PrescriptionItemView> items = p.getItems().stream()
                .map(i -> new PrescriptionItemView(
                        i.getMedicine().getId(),
                        i.getMedicine().getMedicineCode(),
                        i.getMedicine().getGenericName(),
                        i.getMedicine().getBrandName(),
                        i.getMedicine().getDosageForm(),
                        i.getMedicine().getStrength(),
                        i.getMedicine().getUnitPrice(),
                        i.getMedicine().getSafetyWarnings(),
                        i.getDosage(),
                        i.getFrequency(),
                        i.getDurationDays(),
                        i.getQuantity(),
                        i.getNotes()
                ))
                .toList();
        return new PrescriptionView(
                p.getId(),
                p.getPrescriptionCode(),
                p.getPrescribedAt(),
                p.getDoctor().getUser().getFullName(),
                p.getDoctor().getSpecialization(),
                p.getInstructions(),
                p.getStatus(),
                items
        );
    }

    public MedicalReportView toMedicalReportView(MedicalReport r) {
        return new MedicalReportView(
                r.getId(),
                r.getReportCode(),
                r.getTestName(),
                r.getTestCategory(),
                r.getDoctor().getUser().getFullName(),
                r.getRecommendationNotes(),
                r.getResultSummary(),
                r.getAbnormalityFlag(),
                r.getStatus(),
                r.getRecommendedAt(),
                r.getCompletedAt()
        );
    }
}
