package com.medcore.dhms.service;

import com.medcore.dhms.dto.BillingDtos.ChargeItemInput;
import com.medcore.dhms.dto.BillingDtos.CreateInvoiceRequest;
import com.medcore.dhms.dto.Phase2Dtos.AdmitPatientRequest;
import com.medcore.dhms.dto.Phase2Dtos.DischargePatientRequest;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class BedManagementService {

    private final HospitalBedRepository bedRepository;
    private final AdmissionRepository admissionRepository;
    private final DischargeRepository dischargeRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final BillingService billingService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public BedManagementService(
            HospitalBedRepository bedRepository,
            AdmissionRepository admissionRepository,
            DischargeRepository dischargeRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            BillingService billingService,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.bedRepository = bedRepository;
        this.admissionRepository = admissionRepository;
        this.dischargeRepository = dischargeRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.billingService = billingService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getBedOverview() {
        List<HospitalBed> beds = bedRepository.findAllByOrderByWardTypeAscBedCodeAsc();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalBeds", beds.size());
        summary.put("availableBeds", bedRepository.countByStatus("AVAILABLE"));
        summary.put("occupiedBeds", bedRepository.countByStatus("OCCUPIED"));
        summary.put("icuAvailable", bedRepository.countByWardTypeAndStatus("ICU", "AVAILABLE"));
        summary.put("icuTotal", beds.stream().filter(b -> "ICU".equals(b.getWardType())).count());
        summary.put("emergencyAvailable", bedRepository.countByWardTypeAndStatus("EMERGENCY", "AVAILABLE"));
        summary.put("emergencyTotal", beds.stream().filter(b -> "EMERGENCY".equals(b.getWardType())).count());
        summary.put("generalAvailable", bedRepository.countByWardTypeAndStatus("GENERAL_WARD", "AVAILABLE"));
        summary.put("generalTotal", beds.stream().filter(b -> "GENERAL_WARD".equals(b.getWardType())).count());
        summary.put("beds", beds);
        summary.put("activeAdmissions", admissionRepository.findAllByOrderByAdmittedAtDesc());
        summary.put("discharges", dischargeRepository.findAllByOrderByDischargedAtDesc());
        return summary;
    }

    @Transactional
    public Admission admitPatient(AdmitPatientRequest req, User actor, String ipAddress) {
        Patient patient = patientRepository.findById(req.patientId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));

        if (admissionRepository.findByPatientIdAndStatus(patient.getId(), "ADMITTED").isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "ERR_ALREADY_ADMITTED", "Patient already has an active bed admission");
        }

        // Pessimistic DB write lock prevents concurrent duplicate bed allocation
        HospitalBed bed = bedRepository.findByIdForUpdate(req.bedId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_BED_NOT_FOUND", "Hospital bed not found"));

        if (!"AVAILABLE".equals(bed.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "ERR_BED_OCCUPIED", "Bed " + bed.getBedCode() + " is not available");
        }

        Doctor admittingDoctor;
        if (req.admittingDoctorId() != null) {
            admittingDoctor = doctorRepository.findById(req.admittingDoctorId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_DOCTOR_NOT_FOUND", "Doctor not found"));
        } else if (patient.getAssignedDoctor() != null) {
            admittingDoctor = patient.getAssignedDoctor();
        } else {
            admittingDoctor = doctorRepository.findAll().stream().findFirst()
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "ERR_DOCTOR_NOT_FOUND", "Admitting doctor is required"));
        }

        bed.setStatus("OCCUPIED");
        bed.setCurrentPatient(patient);
        bedRepository.save(bed);

        Admission admission = new Admission();
        admission.setAdmissionCode("ADM-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        admission.setPatient(patient);
        admission.setAdmittingDoctor(admittingDoctor);
        admission.setBed(bed);
        admission.setAdmissionType(req.admissionType());
        admission.setReason(req.reason().trim());
        admission.setStatus("ADMITTED");
        admission = admissionRepository.save(admission);

        if ("ICU_TRANSFER".equals(req.admissionType()) || "ICU".equals(bed.getWardType())) {
            patient.setCareStatus("CRITICAL");
        } else {
            patient.setCareStatus("OBSERVATION");
        }
        patientRepository.save(patient);

        notificationService.notifyUser(patient.getUser(), "ADMISSION", "INFO",
                "Hospital Admission Confirmed",
                "Admitted to bed " + bed.getBedCode() + " (" + bed.getWardName() + ").",
                "ADMISSION", admission.getId());

        auditLogService.record(actor, "PATIENT_ADMITTED", "ADMISSION", admission.getAdmissionCode(),
                "Patient=" + patient.getPatientUid() + " bed=" + bed.getBedCode(), ipAddress);

        return admission;
    }

    @Transactional
    public Discharge dischargePatient(Long admissionId, DischargePatientRequest req, Doctor doctor, User actor, String ipAddress) {
        Admission admission = admissionRepository.findById(admissionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_ADMISSION_NOT_FOUND", "Admission not found"));

        if (!"ADMITTED".equals(admission.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_ALREADY_DISCHARGED", "Patient is already discharged");
        }

        HospitalBed bed = bedRepository.findByIdForUpdate(admission.getBed().getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_BED_NOT_FOUND", "Bed not found"));

        long elapsedDays = Math.max(1, Duration.between(admission.getAdmittedAt(), Instant.now()).toDays() + 1);
        int roomDays = req.roomDaysOverride() != null ? req.roomDaysOverride() : (int) elapsedDays;
        BigDecimal roomCharge = bed.getDailyRate().multiply(BigDecimal.valueOf(roomDays));

        admission.setStatus("DISCHARGED");
        admission.setDischargedAt(Instant.now());
        admissionRepository.save(admission);

        bed.setStatus("AVAILABLE");
        bed.setCurrentPatient(null);
        bedRepository.save(bed);

        Patient patient = admission.getPatient();
        patient.setCareStatus("DISCHARGED");
        patientRepository.save(patient);

        Discharge discharge = new Discharge();
        discharge.setDischargeCode("DIS-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        discharge.setAdmission(admission);
        discharge.setPatient(patient);
        discharge.setDischargedByDoctor(doctor != null ? doctor : admission.getAdmittingDoctor());
        discharge.setBed(bed);
        discharge.setDischargeSummary(req.dischargeSummary().trim());
        discharge.setFollowUpInstructions(req.followUpInstructions());
        discharge.setRoomDays(roomDays);
        discharge.setRoomTotalCharge(roomCharge);
        discharge = dischargeRepository.save(discharge);

        // Transparent Room Charge Invoice Entry
        billingService.createInvoice(new CreateInvoiceRequest(
                patient.getId(),
                null,
                List.of(new ChargeItemInput(
                        "ROOM",
                        "Ward Stay: " + bed.getBedCode() + " (" + bed.getWardName() + ") x " + roomDays + " day(s)",
                        roomDays,
                        bed.getDailyRate()
                )),
                "Inpatient room billing for discharge " + discharge.getDischargeCode()
        ), actor, ipAddress);

        notificationService.notifyUser(patient.getUser(), "DISCHARGE", "INFO",
                "Discharge Summary Ready",
                "Discharged from bed " + bed.getBedCode() + ". Room charge: INR " + roomCharge,
                "DISCHARGE", discharge.getId());

        auditLogService.record(actor, "PATIENT_DISCHARGED", "DISCHARGE", discharge.getDischargeCode(),
                "Patient=" + patient.getPatientUid() + " bed=" + bed.getBedCode() + " roomCharge=" + roomCharge, ipAddress);

        return discharge;
    }
}
