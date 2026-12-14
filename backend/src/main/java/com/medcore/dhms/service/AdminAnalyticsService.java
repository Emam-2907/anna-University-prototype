package com.medcore.dhms.service;

import com.medcore.dhms.entity.*;
import com.medcore.dhms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdminAnalyticsService {

    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NurseRepository nurseRepository;
    private final AppointmentRepository appointmentRepository;
    private final AdmissionRepository admissionRepository;
    private final DischargeRepository dischargeRepository;
    private final HospitalBedRepository bedRepository;
    private final EmergencyCaseRepository emergencyCaseRepository;
    private final LabReportRepository labReportRepository;
    private final PharmacyInventoryRepository pharmacyInventoryRepository;
    private final BillingRepository billingRepository;
    private final LoginSecurityEventRepository securityEventRepository;
    private final AuditLogRepository auditLogRepository;

    public AdminAnalyticsService(
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            NurseRepository nurseRepository,
            AppointmentRepository appointmentRepository,
            AdmissionRepository admissionRepository,
            DischargeRepository dischargeRepository,
            HospitalBedRepository bedRepository,
            EmergencyCaseRepository emergencyCaseRepository,
            LabReportRepository labReportRepository,
            PharmacyInventoryRepository pharmacyInventoryRepository,
            BillingRepository billingRepository,
            LoginSecurityEventRepository securityEventRepository,
            AuditLogRepository auditLogRepository) {
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.nurseRepository = nurseRepository;
        this.appointmentRepository = appointmentRepository;
        this.admissionRepository = admissionRepository;
        this.dischargeRepository = dischargeRepository;
        this.bedRepository = bedRepository;
        this.emergencyCaseRepository = emergencyCaseRepository;
        this.labReportRepository = labReportRepository;
        this.pharmacyInventoryRepository = pharmacyInventoryRepository;
        this.billingRepository = billingRepository;
        this.securityEventRepository = securityEventRepository;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getHospitalAnalytics() {
        List<Appointment> appts = appointmentRepository.findAll();
        List<Doctor> doctors = doctorRepository.findAll();
        List<EmergencyCase> emergencies = emergencyCaseRepository.findAll();
        List<HospitalBed> beds = bedRepository.findAll();
        List<LabReport> labReports = labReportRepository.findAll();
        List<PharmacyInventory> inventory = pharmacyInventoryRepository.findAll();
        List<Billing> bills = billingRepository.findAll();

        BigDecimal totalBilled = bills.stream().map(Billing::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCollected = bills.stream().map(Billing::getPaidAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalOutstanding = bills.stream().map(Billing::getRemainingAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        long totalBeds = beds.size();
        long occupiedBeds = beds.stream().filter(b -> "OCCUPIED".equals(b.getStatus())).count();
        long reservedBeds = beds.stream().filter(b -> "RESERVED".equals(b.getStatus())).count();
        long allocatedBeds = occupiedBeds + reservedBeds;
        long availableBeds = beds.stream().filter(b -> "AVAILABLE".equals(b.getStatus())).count();

        long lowStockCount = inventory.stream().filter(i -> i.getStockQuantity() <= i.getReorderLevel()).count();
        long expiringSoonCount = inventory.stream().filter(i -> !i.getExpiryDate().isAfter(LocalDate.now().plusDays(90))).count();
        long totalStockUnits = inventory.stream().mapToLong(PharmacyInventory::getStockQuantity).sum();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalPatients", patientRepository.count());
        out.put("totalAdmissions", admissionRepository.count());
        out.put("activeAdmissions", admissionRepository.countByStatus("ADMITTED"));
        out.put("totalDischarges", dischargeRepository.count());

        out.put("appointments", Map.of(
                "total", appts.size(),
                "scheduled", appts.stream().filter(a -> "SCHEDULED".equals(a.getStatus())).count(),
                "completed", appts.stream().filter(a -> "COMPLETED".equals(a.getStatus())).count(),
                "cancelled", appts.stream().filter(a -> "CANCELLED".equals(a.getStatus())).count()
        ));

        out.put("doctors", Map.of(
                "total", doctors.size(),
                "available", doctors.stream().filter(d -> "AVAILABLE".equals(d.getAvailabilityStatus())).count(),
                "onEmergency", doctors.stream().filter(Doctor::isEmergencyDuty).count(),
                "offDuty", doctors.stream().filter(d -> "OFF_DUTY".equals(d.getAvailabilityStatus())).count()
        ));

        out.put("nursesTotal", nurseRepository.count());

        out.put("emergencies", Map.of(
                "total", emergencies.size(),
                "critical", emergencies.stream().filter(e -> "CRITICAL".equals(e.getSeverityLevel())).count(),
                "active", emergencies.stream().filter(e -> !"DISCHARGED".equals(e.getStatus())).count()
        ));

        out.put("beds", Map.of(
                "total", totalBeds,
                "occupied", allocatedBeds,
                "admitted", occupiedBeds,
                "reserved", reservedBeds,
                "available", availableBeds,
                "occupancyPercent", totalBeds == 0 ? 0 : Math.round((allocatedBeds * 100.0) / totalBeds)
        ));

        out.put("laboratory", Map.of(
                "totalRequests", labReports.size(),
                "pending", labReports.stream().filter(r -> !"DOCTOR_REVIEWED".equals(r.getStatus())).count(),
                "reviewed", labReports.stream().filter(r -> "DOCTOR_REVIEWED".equals(r.getStatus())).count(),
                "criticalResults", labReports.stream().filter(r -> "CRITICAL".equals(r.getAbnormalityFlag())).count()
        ));

        out.put("pharmacy", Map.of(
                "batches", inventory.size(),
                "totalUnits", totalStockUnits,
                "lowStockCount", lowStockCount,
                "expiringSoonCount", expiringSoonCount
        ));

        out.put("finance", Map.of(
                "totalBilled", totalBilled,
                "revenueCollected", totalCollected,
                "outstandingPayments", totalOutstanding
        ));

        out.put("securityEvents", securityEventRepository.findTop50ByOrderByCreatedAtDesc());
        out.put("recentAuditLogs", auditLogRepository.findTop50ByOrderByCreatedAtDesc());
        out.put("patientsList", patientRepository.findAll());
        out.put("nursesList", nurseRepository.findAllByOrderByNurseCodeAsc());
        return out;
    }
}
