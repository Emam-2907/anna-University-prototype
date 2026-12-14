package com.medcore.dhms.service;

import com.medcore.dhms.dto.BillingDtos.AddChargeItemRequest;
import com.medcore.dhms.dto.BillingDtos.ChargeItemInput;
import com.medcore.dhms.dto.BillingDtos.CreateInvoiceRequest;
import com.medcore.dhms.dto.DoctorDtos.*;
import com.medcore.dhms.dto.PatientDtos.*;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Year;
import java.util.*;

@Service
public class DoctorService {

    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final MedicineRepository medicineRepository;
    private final MedicalReportRepository medicalReportRepository;
    private final PatientConsentRepository consentRepository;
    private final EmergencyCaseRepository emergencyCaseRepository;
    private final BillingRepository billingRepository;
    private final BillingService billingService;
    private final PatientService patientService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public DoctorService(
            DoctorRepository doctorRepository,
            PatientRepository patientRepository,
            AppointmentRepository appointmentRepository,
            MedicalRecordRepository medicalRecordRepository,
            PrescriptionRepository prescriptionRepository,
            MedicineRepository medicineRepository,
            MedicalReportRepository medicalReportRepository,
            PatientConsentRepository consentRepository,
            EmergencyCaseRepository emergencyCaseRepository,
            BillingRepository billingRepository,
            BillingService billingService,
            PatientService patientService,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.appointmentRepository = appointmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.medicineRepository = medicineRepository;
        this.medicalReportRepository = medicalReportRepository;
        this.consentRepository = consentRepository;
        this.emergencyCaseRepository = emergencyCaseRepository;
        this.billingRepository = billingRepository;
        this.billingService = billingService;
        this.patientService = patientService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public DoctorSummaryView getProfile(Doctor doctor) {
        return patientService.toDoctorSummary(doctor);
    }

    @Transactional
    public DoctorSummaryView updateAvailability(Doctor doctor, UpdateDoctorAvailabilityRequest req, String ipAddress) {
        doctor.setAvailabilityStatus(req.availabilityStatus());
        doctor.setEmergencyDuty(req.emergencyDuty());
        doctor = doctorRepository.save(doctor);
        auditLogService.record(doctor.getUser(), "DOCTOR_AVAILABILITY_UPDATED", "DOCTOR", doctor.getDoctorCode(),
                "Status=" + req.availabilityStatus() + " emergencyDuty=" + req.emergencyDuty(), ipAddress);
        return patientService.toDoctorSummary(doctor);
    }

    @Transactional(readOnly = true)
    public List<AppointmentView> getSchedule(Doctor doctor) {
        return appointmentRepository.findByDoctorIdOrderByScheduledAtAsc(doctor.getId()).stream()
                .map(patientService::toAppointmentView)
                .toList();
    }

    @Transactional
    public AppointmentView updateAppointmentStatus(Doctor doctor, Long appointmentId, UpdateAppointmentStatusRequest req, String ipAddress) {
        Appointment appt = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_APPOINTMENT_NOT_FOUND", "Appointment not found"));
        if (!appt.getDoctor().getId().equals(doctor.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Appointment belongs to another doctor");
        }
        appt.setStatus(req.status());
        if (req.clinicalNotes() != null) {
            appt.setClinicalNotes(req.clinicalNotes().trim());
        }
        appt = appointmentRepository.save(appt);

        notificationService.notifyUser(
                appt.getPatient().getUser(), "APPOINTMENT", "INFO",
                "Appointment Status Updated",
                "Appointment " + appt.getAppointmentCode() + " is now " + appt.getStatus(),
                "APPOINTMENT", appt.getId());

        auditLogService.record(doctor.getUser(), "APPOINTMENT_STATUS_UPDATED", "APPOINTMENT", appt.getAppointmentCode(),
                "Status changed to " + req.status(), ipAddress);

        return patientService.toAppointmentView(appt);
    }

    @Transactional(readOnly = true)
    public List<AssignedPatientView> getAuthorizedPatients(Doctor doctor) {
        Map<Long, Patient> authorizedMap = new LinkedHashMap<>();

        patientRepository.findByAssignedDoctorIdOrderByCareStatusAsc(doctor.getId())
                .forEach(p -> authorizedMap.put(p.getId(), p));

        consentRepository.findByDoctorIdAndGrantedTrue(doctor.getId())
                .forEach(c -> authorizedMap.put(c.getPatient().getId(), c.getPatient()));

        emergencyCaseRepository.findByAssignedDoctorIdOrderByPriorityScoreDesc(doctor.getId())
                .stream()
                .filter(ec -> ec.getPatient() != null)
                .forEach(ec -> authorizedMap.put(ec.getPatient().getId(), ec.getPatient()));

        return authorizedMap.values().stream()
                .filter(p -> isDoctorAuthorizedForPatient(doctor, p))
                .map(p -> toAssignedPatientView(doctor, p))
                .sorted(Comparator.comparing(AssignedPatientView::attentionRequired).reversed()
                        .thenComparing(AssignedPatientView::fullName))
                .toList();
    }

    @Transactional
    public Map<String, Object> getAuthorizedPatientDossier(Doctor doctor, Long patientId, String ipAddress) {
        Patient patient = requireAuthorizedPatient(doctor, patientId, ipAddress);

        auditLogService.record(doctor.getUser(), "PATIENT_RECORD_ACCESSED", "PATIENT", patient.getPatientUid(),
                "Doctor " + doctor.getDoctorCode() + " viewed authorized clinical dossier", ipAddress);

        Map<String, Object> dossier = new LinkedHashMap<>();
        dossier.put("profile", patientService.getProfile(patient));
        dossier.put("medicalHistory", patientService.getMedicalHistory(patient));
        dossier.put("prescriptions", patientService.getPrescriptions(patient));
        dossier.put("reports", patientService.getMedicalReports(patient));
        return dossier;
    }

    @Transactional
    public MedicalRecordView createConsultation(Doctor doctor, CreateConsultationRequest req, String ipAddress) {
        Patient patient = requireAuthorizedPatient(doctor, req.patientId(), ipAddress);

        MedicalRecord record = new MedicalRecord();
        record.setRecordCode("REC-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        record.setPatient(patient);
        record.setDoctor(doctor);
        record.setChiefComplaint(req.chiefComplaint().trim());
        record.setDiagnosis(req.diagnosis().trim());
        record.setTreatmentPlan(req.treatmentPlan().trim());
        record.setTreatmentProgress(req.treatmentProgress());
        record.setVitalsSummary(req.vitalsSummary() == null ? null : req.vitalsSummary().trim());
        record.setClinicalAttentionRequired(req.clinicalAttentionRequired() || "CRITICAL".equals(req.treatmentProgress()));
        record.setVisitDate(Instant.now());

        if (req.appointmentId() != null) {
            Appointment appt = appointmentRepository.findById(req.appointmentId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_APPOINTMENT_NOT_FOUND", "Appointment not found"));
            if (!appt.getPatient().getId().equals(patient.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_MISMATCH", "Appointment does not match patient");
            }
            record.setAppointment(appt);
            appt.setStatus("COMPLETED");
            appointmentRepository.save(appt);
        }

        if ("CRITICAL".equals(req.treatmentProgress())) {
            patient.setCareStatus("CRITICAL");
            patientRepository.save(patient);
        }

        record = medicalRecordRepository.save(record);

        notificationService.notifyUser(
                patient.getUser(), "CLINICAL", record.isClinicalAttentionRequired() ? "WARNING" : "INFO",
                "Consultation Summary Added",
                "Dr. " + doctor.getUser().getFullName() + " recorded consultation " + record.getRecordCode() + " (" + record.getDiagnosis() + ").",
                "MEDICAL_RECORD", record.getId());

        auditLogService.record(doctor.getUser(), "MEDICAL_RECORD_CREATED", "MEDICAL_RECORD", record.getRecordCode(),
                "Created consultation record for patient=" + patient.getPatientUid(), ipAddress);

        return patientService.toMedicalRecordView(record);
    }

    @Transactional
    public PrescriptionView createPrescription(Doctor doctor, CreatePrescriptionRequest req, String ipAddress) {
        Patient patient = requireAuthorizedPatient(doctor, req.patientId(), ipAddress);

        Prescription rx = new Prescription();
        rx.setPrescriptionCode("RX-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        rx.setPatient(patient);
        rx.setDoctor(doctor);
        rx.setInstructions(req.instructions());
        rx.setPrescribedAt(Instant.now());

        if (req.medicalRecordId() != null) {
            MedicalRecord mr = medicalRecordRepository.findById(req.medicalRecordId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_RECORD_NOT_FOUND", "Medical record not found"));
            rx.setMedicalRecord(mr);
        }

        List<ChargeItemInput> medicineCharges = new ArrayList<>();
        for (PrescriptionLineRequest line : req.items()) {
            Medicine med = medicineRepository.findById(line.medicineId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_MEDICINE_NOT_FOUND", "Medicine ID " + line.medicineId() + " not found"));
            PrescriptionItem item = new PrescriptionItem();
            item.setPrescription(rx);
            item.setMedicine(med);
            item.setDosage(line.dosage().trim());
            item.setFrequency(line.frequency().trim());
            item.setDurationDays(line.durationDays());
            item.setQuantity(line.quantity());
            item.setNotes(line.notes());
            rx.getItems().add(item);

            medicineCharges.add(new ChargeItemInput(
                    "MEDICINE",
                    "[" + rx.getPrescriptionCode() + "] " + med.getBrandName() + " (" + med.getGenericName() + " " + med.getStrength() + ")",
                    line.quantity(),
                    med.getUnitPrice()
            ));
        }

        rx = prescriptionRepository.save(rx);

        // Reflect prescribed medicines transparently on patient's open bill or create a new pharmacy invoice
        addChargesToLatestOrNewInvoice(patient, medicineCharges,
                "Pharmacy prescription " + rx.getPrescriptionCode(), doctor.getUser(), ipAddress);

        notificationService.notifyUser(
                patient.getUser(), "PRESCRIPTION", "INFO",
                "New Digital Prescription " + rx.getPrescriptionCode(),
                "Dr. " + doctor.getUser().getFullName() + " issued a prescription with " + rx.getItems().size() + " medicine(s).",
                "PRESCRIPTION", rx.getId());

        auditLogService.record(doctor.getUser(), "PRESCRIPTION_CREATED", "PRESCRIPTION", rx.getPrescriptionCode(),
                "Issued prescription for patient=" + patient.getPatientUid() + " items=" + rx.getItems().size(), ipAddress);

        return patientService.toPrescriptionView(rx);
    }

    @Transactional
    public MedicalReportView recommendTest(Doctor doctor, RecommendTestRequest req, String ipAddress) {
        Patient patient = requireAuthorizedPatient(doctor, req.patientId(), ipAddress);

        MedicalReport report = new MedicalReport();
        report.setReportCode("REP-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        report.setPatient(patient);
        report.setDoctor(doctor);
        report.setTestName(req.testName().trim());
        report.setTestCategory(req.testCategory().trim());
        report.setRecommendationNotes(req.recommendationNotes());
        report.setAbnormalityFlag("PENDING");
        report.setStatus("RECOMMENDED");
        report.setRecommendedAt(Instant.now());

        if (req.medicalRecordId() != null) {
            MedicalRecord mr = medicalRecordRepository.findById(req.medicalRecordId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_RECORD_NOT_FOUND", "Medical record not found"));
            report.setMedicalRecord(mr);
        }

        report = medicalReportRepository.save(report);

        notificationService.notifyUser(
                patient.getUser(), "DIAGNOSTICS", "INFO",
                "Diagnostic Test Recommended",
                "Dr. " + doctor.getUser().getFullName() + " recommended: " + report.getTestName(),
                "MEDICAL_REPORT", report.getId());

        auditLogService.record(doctor.getUser(), "TEST_RECOMMENDED", "MEDICAL_REPORT", report.getReportCode(),
                "Recommended test=" + report.getTestName() + " for patient=" + patient.getPatientUid(), ipAddress);

        return patientService.toMedicalReportView(report);
    }

    @Transactional
    public MedicalReportView updateReportResult(Doctor doctor, Long reportId, UpdateReportResultRequest req, String ipAddress) {
        MedicalReport report = medicalReportRepository.findById(reportId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_REPORT_NOT_FOUND", "Medical report not found"));
        requireAuthorizedPatient(doctor, report.getPatient().getId(), ipAddress);

        report.setResultSummary(req.resultSummary().trim());
        report.setAbnormalityFlag(req.abnormalityFlag());
        report.setStatus(req.status());
        if ("COMPLETED".equals(req.status())) {
            report.setCompletedAt(Instant.now());
        }
        report = medicalReportRepository.save(report);

        if ("CRITICAL".equals(req.abnormalityFlag()) || "ABNORMAL".equals(req.abnormalityFlag())) {
            notificationService.notifyUser(
                    report.getPatient().getUser(), "DIAGNOSTICS",
                    "CRITICAL".equals(req.abnormalityFlag()) ? "CRITICAL" : "WARNING",
                    "Diagnostic Report Updated (" + req.abnormalityFlag() + ")",
                    report.getTestName() + " results are ready. Please review with your physician.",
                    "MEDICAL_REPORT", report.getId());
        }

        auditLogService.record(doctor.getUser(), "MEDICAL_REPORT_UPDATED", "MEDICAL_REPORT", report.getReportCode(),
                "Flag=" + req.abnormalityFlag() + " status=" + req.status(), ipAddress);

        return patientService.toMedicalReportView(report);
    }

    @Transactional
    public PatientProfileView updatePatientStatus(Doctor doctor, Long patientId, UpdatePatientStatusRequest req, String ipAddress) {
        Patient patient = requireAuthorizedPatient(doctor, patientId, ipAddress);
        patient.setCareStatus(req.careStatus());
        patient = patientRepository.save(patient);

        notificationService.notifyUser(
                patient.getUser(), "CARE_STATUS", "CRITICAL".equals(req.careStatus()) ? "CRITICAL" : "INFO",
                "Care Status Updated to " + req.careStatus(),
                req.notes() != null && !req.notes().isBlank() ? req.notes().trim() : "Updated by Dr. " + doctor.getUser().getFullName(),
                "PATIENT", patient.getId());

        auditLogService.record(doctor.getUser(), "PATIENT_STATUS_UPDATED", "PATIENT", patient.getPatientUid(),
                "Care status changed to " + req.careStatus(), ipAddress);

        return patientService.getProfile(patient);
    }

    public Patient requireAuthorizedPatient(Doctor doctor, Long patientId, String ipAddress) {
        Patient patient = patientRepository.findById(patientId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));
        if (!isDoctorAuthorizedForPatient(doctor, patient)) {
            auditLogService.recordFailure(doctor.getUser().getId(), "ROLE_DOCTOR", "UNAUTHORIZED_PATIENT_ACCESS",
                    "PATIENT", patient.getPatientUid(), "Doctor attempted access without consent or assignment", ipAddress);
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_CONSENT_REQUIRED",
                    "Doctor is not authorized to access this patient's records without assignment or active consent");
        }
        return patient;
    }

    public boolean isDoctorAuthorizedForPatient(Doctor doctor, Patient patient) {
        // Explicit consent check: if a consent record exists and is revoked, deny unless active emergency assignment
        Optional<PatientConsent> explicitConsent = consentRepository.findByPatientIdAndDoctorIdAndScope(
                patient.getId(), doctor.getId(), "FULL_CLINICAL_HISTORY");
        if (explicitConsent.isPresent()) {
            if (explicitConsent.get().isGranted()) {
                return true;
            }
            return isEmergencyAssigned(doctor, patient);
        }

        if (patient.getAssignedDoctor() != null && patient.getAssignedDoctor().getId().equals(doctor.getId())) {
            return true;
        }
        return isEmergencyAssigned(doctor, patient);
    }

    private boolean isEmergencyAssigned(Doctor doctor, Patient patient) {
        return emergencyCaseRepository.findByAssignedDoctorIdOrderByPriorityScoreDesc(doctor.getId()).stream()
                .anyMatch(ec -> ec.getPatient() != null
                        && ec.getPatient().getId().equals(patient.getId())
                        && !"DISCHARGED".equals(ec.getStatus()));
    }

    private AssignedPatientView toAssignedPatientView(Doctor doctor, Patient p) {
        List<MedicalRecord> records = medicalRecordRepository.findByPatientIdOrderByVisitDateDesc(p.getId());
        List<MedicalReport> reports = medicalReportRepository.findByPatientIdOrderByRecommendedAtDesc(p.getId());

        boolean attention = "CRITICAL".equals(p.getCareStatus())
                || "OBSERVATION".equals(p.getCareStatus())
                || records.stream().anyMatch(MedicalRecord::isClinicalAttentionRequired)
                || reports.stream().anyMatch(r -> "CRITICAL".equals(r.getAbnormalityFlag()) || "ABNORMAL".equals(r.getAbnormalityFlag()));

        Instant lastVisit = records.isEmpty() ? null : records.get(0).getVisitDate();
        boolean consent = consentRepository.existsByPatientIdAndDoctorIdAndGrantedTrue(p.getId(), doctor.getId());

        return new AssignedPatientView(
                p.getId(),
                p.getPatientUid(),
                p.getUser().getFullName(),
                p.getGender(),
                p.getBloodGroup(),
                p.getCareStatus(),
                p.getAllergies(),
                p.getChronicConditions(),
                attention,
                consent,
                lastVisit
        );
    }

    private void addChargesToLatestOrNewInvoice(
            Patient patient, List<ChargeItemInput> charges, String note, User actor, String ipAddress) {
        List<Billing> bills = billingRepository.findByPatientIdOrderByIssuedAtDesc(patient.getId());
        Billing openBill = bills.stream()
                .filter(b -> !"PAID".equals(b.getStatus()) && !"WAIVED".equals(b.getStatus()))
                .findFirst()
                .orElse(null);

        if (openBill != null) {
            for (ChargeItemInput item : charges) {
                billingService.addChargeToInvoice(openBill.getId(),
                        new AddChargeItemRequest(item.category(), item.description(), item.quantity(), item.unitAmount()),
                        actor, ipAddress);
            }
        } else {
            billingService.createInvoice(new CreateInvoiceRequest(patient.getId(), null, charges, note), actor, ipAddress);
        }
    }
}
