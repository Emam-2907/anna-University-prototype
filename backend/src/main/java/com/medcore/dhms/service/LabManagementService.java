package com.medcore.dhms.service;

import com.medcore.dhms.dto.BillingDtos.ChargeItemInput;
import com.medcore.dhms.dto.BillingDtos.CreateInvoiceRequest;
import com.medcore.dhms.dto.Phase2Dtos.BookLabTestRequest;
import com.medcore.dhms.dto.Phase2Dtos.LabDoctorReviewRequest;
import com.medcore.dhms.dto.Phase2Dtos.UpdateLabStatusRequest;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class LabManagementService {

    private static final Set<String> ALLOWED_MIME = Set.of(
            "application/pdf", "image/png", "image/jpeg", "text/plain"
    );
    private static final Set<String> ALLOWED_FLAGS = Set.of(
            "PENDING", "NORMAL", "ABNORMAL", "CRITICAL"
    );

    private final LabTestRepository labTestRepository;
    private final LabReportRepository labReportRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NurseRepository nurseRepository;
    private final NurseAssignmentRepository nurseAssignmentRepository;
    private final MedicalRecordRepository medicalRecordRepository;
    private final MedicalReportRepository medicalReportRepository;
    private final BillingService billingService;
    private final DoctorService doctorService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;
    private final Path uploadRoot;

    public LabManagementService(
            LabTestRepository labTestRepository,
            LabReportRepository labReportRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            NurseRepository nurseRepository,
            NurseAssignmentRepository nurseAssignmentRepository,
            MedicalRecordRepository medicalRecordRepository,
            MedicalReportRepository medicalReportRepository,
            BillingService billingService,
            DoctorService doctorService,
            NotificationService notificationService,
            AuditLogService auditLogService,
            @Value("${dhms.storage.upload-dir:./uploads/lab-reports}") String uploadDir) {
        this.labTestRepository = labTestRepository;
        this.labReportRepository = labReportRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.nurseRepository = nurseRepository;
        this.nurseAssignmentRepository = nurseAssignmentRepository;
        this.medicalRecordRepository = medicalRecordRepository;
        this.medicalReportRepository = medicalReportRepository;
        this.billingService = billingService;
        this.doctorService = doctorService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @Transactional(readOnly = true)
    public List<LabTest> listCatalog() {
        return labTestRepository.findByActiveTrueOrderByTestNameAsc();
    }

    @Transactional
    public LabReport bookTest(BookLabTestRequest req, User actor, String ipAddress) {
        Patient patient = patientRepository.findById(req.patientId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));
        if (actor != null && actor.getRole() != null && "ROLE_DOCTOR".equals(actor.getRole().getName())) {
            Doctor actingDoctor = doctorRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Doctor profile required"));
            doctorService.requireAuthorizedPatient(actingDoctor, patient.getId(), ipAddress);
        }
        LabTest test = labTestRepository.findById(req.labTestId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Lab test not found"));

        Doctor doctor;
        if (req.doctorId() != null) {
            doctor = doctorRepository.findById(req.doctorId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Doctor not found"));
        } else if (patient.getAssignedDoctor() != null) {
            doctor = patient.getAssignedDoctor();
        } else {
            doctor = doctorRepository.findAll().stream().findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ERR_DOCTOR_NOT_FOUND", "Ordering doctor required"));
        }

        MedicalRecord mr = null;
        if (req.medicalRecordId() != null) {
            mr = medicalRecordRepository.findById(req.medicalRecordId()).orElse(null);
        }

        // Sync with Phase 1 MedicalReport table
        MedicalReport medRep = new MedicalReport();
        medRep.setReportCode("REP-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        medRep.setPatient(patient);
        medRep.setDoctor(doctor);
        medRep.setMedicalRecord(mr);
        medRep.setTestName(test.getTestName());
        medRep.setTestCategory(test.getCategory());
        medRep.setRecommendationNotes("Lab booking " + test.getTestCode() + " (" + test.getSampleType() + ")");
        medRep.setStatus("RECOMMENDED");
        medRep.setAbnormalityFlag("PENDING");
        medRep = medicalReportRepository.save(medRep);

        LabReport lr = new LabReport();
        lr.setLabReportCode("LAB-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        lr.setPatient(patient);
        lr.setDoctor(doctor);
        lr.setLabTest(test);
        lr.setMedicalRecord(mr);
        lr.setMedicalReport(medRep);
        lr.setStatus("REQUESTED");
        lr.setSampleBarcode("SMP-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        lr = labReportRepository.save(lr);

        // Transparent Lab Charge Invoice
        billingService.createInvoice(new CreateInvoiceRequest(
                patient.getId(), null,
                List.of(new ChargeItemInput("TEST", test.getTestName() + " (" + lr.getLabReportCode() + ")", 1, test.getStandardFee())),
                "Laboratory test charge for " + lr.getLabReportCode()
        ), actor, ipAddress);

        notificationService.notifyUser(patient.getUser(), "LABORATORY", "INFO",
                "Laboratory Test Scheduled",
                test.getTestName() + " (" + lr.getLabReportCode() + ") requested. Sample barcode: " + lr.getSampleBarcode(),
                "LAB_REPORT", lr.getId());

        auditLogService.record(actor, "LAB_TEST_BOOKED", "LAB_REPORT", lr.getLabReportCode(),
                "Booked " + test.getTestCode() + " for patient=" + patient.getPatientUid(), ipAddress);

        return lr;
    }

    @Transactional
    public LabReport updateSampleStatus(Long labReportId, UpdateLabStatusRequest req, User actor, String ipAddress) {
        LabReport lr = labReportRepository.findById(labReportId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Lab report not found"));
        lr.setStatus(req.status());
        if (req.sampleBarcode() != null && !req.sampleBarcode().isBlank()) {
            lr.setSampleBarcode(req.sampleBarcode().trim());
        }
        if ("SAMPLE_COLLECTED".equals(req.status())) {
            lr.setCollectedAt(Instant.now());
        }
        lr = labReportRepository.save(lr);

        if (lr.getMedicalReport() != null) {
            lr.getMedicalReport().setStatus("SAMPLE_COLLECTED".equals(req.status()) ? "SAMPLE_COLLECTED" : "IN_LAB");
            medicalReportRepository.save(lr.getMedicalReport());
        }

        auditLogService.record(actor, "LAB_STATUS_UPDATED", "LAB_REPORT", lr.getLabReportCode(),
                "Status=" + req.status(), ipAddress);
        return lr;
    }

    @Transactional
    public LabReport uploadResultAndDocument(
            Long labReportId, String resultSummary, String abnormalityFlag,
            MultipartFile file, User actor, String ipAddress) {
        if (abnormalityFlag == null || !ALLOWED_FLAGS.contains(abnormalityFlag)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_VALIDATION_FAILED",
                    "Abnormality flag must be PENDING, NORMAL, ABNORMAL, or CRITICAL");
        }
        LabReport lr = labReportRepository.findById(labReportId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Lab report not found"));
        if ("ROLE_DOCTOR".equals(actor.getRole().getName())) {
            Doctor doc = doctorRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Doctor profile required"));
            doctorService.requireAuthorizedPatient(doc, lr.getPatient().getId(), ipAddress);
        }

        lr.setResultSummary(resultSummary.trim());
        lr.setAbnormalityFlag(abnormalityFlag);
        lr.setStatus("UPLOADED");
        lr.setUploadedAt(Instant.now());

        if (file != null && !file.isEmpty()) {
            String mime = file.getContentType() != null ? file.getContentType() : "application/octet-stream";
            if (!ALLOWED_MIME.contains(mime)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_INVALID_FILE_TYPE",
                        "Only PDF, PNG, JPEG, or TXT lab report attachments are permitted");
            }
            try {
                byte[] bytes = file.getBytes();
                lr.setDocumentContent(bytes);
                String safeExt = switch (mime) {
                    case "application/pdf" -> ".pdf";
                    case "image/png" -> ".png";
                    case "image/jpeg" -> ".jpg";
                    default -> ".txt";
                };
                String storedName = lr.getLabReportCode() + "-" + UUID.randomUUID().toString().substring(0, 8) + safeExt;
                lr.setDocumentFilename(file.getOriginalFilename() != null ? file.getOriginalFilename() : storedName);
                lr.setDocumentMimeType(mime);
                try {
                    Files.createDirectories(uploadRoot);
                    Path target = uploadRoot.resolve(storedName).normalize();
                    if (!target.startsWith(uploadRoot)) {
                        throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_INVALID_PATH", "Invalid storage path");
                    }
                    Files.write(target, bytes);
                    lr.setDocumentStoragePath(target.toString());
                } catch (IOException ignoredDisk) {
                    // DB LONGBLOB documentContent remains authoritative across stateless/container restarts
                }
            } catch (IOException ex) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "ERR_UPLOAD_FAILED", "Failed to store lab document securely");
            }
        }

        lr = labReportRepository.save(lr);

        if (lr.getMedicalReport() != null) {
            MedicalReport mr = lr.getMedicalReport();
            mr.setResultSummary(lr.getResultSummary());
            mr.setAbnormalityFlag(abnormalityFlag);
            mr.setStatus("COMPLETED");
            mr.setCompletedAt(Instant.now());
            medicalReportRepository.save(mr);
        }

        String sev = "CRITICAL".equals(abnormalityFlag) ? "CRITICAL" : "ABNORMAL".equals(abnormalityFlag) ? "WARNING" : "INFO";
        notificationService.notifyUser(lr.getDoctor().getUser(), "LABORATORY", sev,
                "Lab Report Uploaded for Review: " + lr.getLabReportCode(),
                lr.getLabTest().getTestName() + " (" + abnormalityFlag + ") ready for physician review.",
                "LAB_REPORT", lr.getId());
        notificationService.notifyUser(lr.getPatient().getUser(), "LABORATORY", sev,
                "Laboratory Report Available",
                lr.getLabTest().getTestName() + " (" + lr.getLabReportCode() + ") results uploaded.",
                "LAB_REPORT", lr.getId());

        auditLogService.record(actor, "LAB_RESULT_UPLOADED", "LAB_REPORT", lr.getLabReportCode(),
                "Flag=" + abnormalityFlag + " hasDocument=" + (lr.getDocumentStoragePath() != null), ipAddress);

        return lr;
    }

    @Transactional
    public LabReport doctorReviewReport(Long labReportId, Doctor doctor, LabDoctorReviewRequest req, String ipAddress) {
        LabReport lr = labReportRepository.findById(labReportId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Lab report not found"));
        doctorService.requireAuthorizedPatient(doctor, lr.getPatient().getId(), ipAddress);
        lr.setAbnormalityFlag(req.abnormalityFlag());
        lr.setDoctorReviewNotes(req.doctorReviewNotes());
        lr.setStatus("DOCTOR_REVIEWED");
        lr.setReviewedAt(Instant.now());
        lr = labReportRepository.save(lr);

        if (lr.getMedicalReport() != null) {
            lr.getMedicalReport().setAbnormalityFlag(req.abnormalityFlag());
            lr.getMedicalReport().setStatus("COMPLETED");
            medicalReportRepository.save(lr.getMedicalReport());
        }

        notificationService.notifyUser(lr.getPatient().getUser(), "LABORATORY", "INFO",
                "Doctor Reviewed Your Lab Report",
                "Dr. " + doctor.getUser().getFullName() + " reviewed " + lr.getLabTest().getTestName() + ".",
                "LAB_REPORT", lr.getId());

        auditLogService.record(doctor.getUser(), "LAB_REPORT_REVIEWED", "LAB_REPORT", lr.getLabReportCode(),
                "Doctor reviewed flag=" + req.abnormalityFlag(), ipAddress);
        return lr;
    }

    @Transactional
    public LoadedLabDocument loadAuthorizedDocument(Long labReportId, User actor, Patient actingPatient, String ipAddress) {
        LabReport lr = labReportRepository.findById(labReportId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Lab report not found"));
        String role = actor.getRole().getName();
        if ("ROLE_PATIENT".equals(role)) {
            if (actingPatient == null || !lr.getPatient().getId().equals(actingPatient.getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Cannot access another patient's lab document");
            }
        } else if ("ROLE_DOCTOR".equals(role)) {
            Doctor doc = doctorRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Doctor profile required"));
            doctorService.requireAuthorizedPatient(doc, lr.getPatient().getId(), ipAddress);
        } else if ("ROLE_NURSE".equals(role)) {
            Nurse nurse = nurseRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Nurse profile required"));
            if (!nurseAssignmentRepository.existsByNurseIdAndPatientIdAndActiveTrue(nurse.getId(), lr.getPatient().getId())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ERR_NURSE_NOT_ASSIGNED", "Nurse not assigned to patient");
            }
        }

        byte[] bytes = lr.getDocumentContent();
        if (bytes == null || bytes.length == 0) {
            if (lr.getDocumentStoragePath() == null) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCUMENT_NOT_FOUND", "No attachment uploaded for this report");
            }
            try {
                Path p = Paths.get(lr.getDocumentStoragePath()).toAbsolutePath().normalize();
                bytes = Files.readAllBytes(p);
            } catch (IOException ex) {
                throw new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCUMENT_NOT_FOUND", "Stored lab document unavailable");
            }
        }
        auditLogService.record(actor, "LAB_DOCUMENT_ACCESSED", "PATIENT", lr.getPatient().getPatientUid(),
                "Accessed secure lab attachment for " + lr.getLabReportCode(), ipAddress);
        return new LoadedLabDocument(lr.getDocumentFilename(), lr.getDocumentMimeType(), bytes);
    }

    public record LoadedLabDocument(String filename, String mimeType, byte[] bytes) {}

    @Transactional(readOnly = true)
    public List<LabReport> getReportsForActor(User actor) {
        List<LabReport> all = labReportRepository.findAllByOrderByRequestedAtDesc();
        String role = actor.getRole().getName();
        if ("ROLE_DOCTOR".equals(role)) {
            Doctor doc = doctorRepository.findByUserId(actor.getId()).orElse(null);
            if (doc == null) return List.of();
            return all.stream()
                    .filter(r -> doctorService.isDoctorAuthorizedForPatient(doc, r.getPatient()))
                    .toList();
        }
        if ("ROLE_NURSE".equals(role)) {
            Nurse nurse = nurseRepository.findByUserId(actor.getId()).orElse(null);
            if (nurse == null) return List.of();
            return all.stream()
                    .filter(r -> nurseAssignmentRepository.existsByNurseIdAndPatientIdAndActiveTrue(nurse.getId(), r.getPatient().getId()))
                    .toList();
        }
        return all;
    }

    @Transactional(readOnly = true)
    public List<LabReport> getAllReports() {
        return labReportRepository.findAllByOrderByRequestedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<LabReport> getPatientReports(Long patientId) {
        return labReportRepository.findByPatientIdOrderByRequestedAtDesc(patientId);
    }
}
