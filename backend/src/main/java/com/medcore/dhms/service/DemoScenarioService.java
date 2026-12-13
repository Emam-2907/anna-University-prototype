package com.medcore.dhms.service;

import com.medcore.dhms.dto.AuthDtos.*;
import com.medcore.dhms.dto.DoctorDtos.*;
import com.medcore.dhms.dto.EmergencyDtos.RegisterEmergencyRequest;
import com.medcore.dhms.dto.PatientDtos.BookAppointmentRequest;
import com.medcore.dhms.dto.Phase2Dtos.*;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.medcore.dhms.exception.ApiException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class DemoScenarioService {

    private final boolean demoEnabled;
    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NurseRepository nurseRepository;
    private final MedicineRepository medicineRepository;
    private final LabTestRepository labTestRepository;
    private final HospitalBedRepository bedRepository;
    private final AuthService authService;
    private final PatientService patientService;
    private final DoctorService doctorService;
    private final NurseService nurseService;
    private final EmergencyService emergencyService;
    private final EmergencyDispatchService dispatchService;
    private final LabManagementService labService;
    private final BedManagementService bedService;
    private final AiClinicalSupportService aiService;
    private final TelemedicineService telemedicineService;

    public DemoScenarioService(
            @Value("${dhms.demo.enabled:true}") boolean demoEnabled,
            UserRepository userRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            NurseRepository nurseRepository,
            MedicineRepository medicineRepository,
            LabTestRepository labTestRepository,
            HospitalBedRepository bedRepository,
            AuthService authService,
            PatientService patientService,
            DoctorService doctorService,
            NurseService nurseService,
            EmergencyService emergencyService,
            EmergencyDispatchService dispatchService,
            LabManagementService labService,
            BedManagementService bedService,
            AiClinicalSupportService aiService,
            TelemedicineService telemedicineService) {
        this.demoEnabled = demoEnabled;
        this.userRepository = userRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.nurseRepository = nurseRepository;
        this.medicineRepository = medicineRepository;
        this.labTestRepository = labTestRepository;
        this.bedRepository = bedRepository;
        this.authService = authService;
        this.patientService = patientService;
        this.doctorService = doctorService;
        this.nurseService = nurseService;
        this.emergencyService = emergencyService;
        this.dispatchService = dispatchService;
        this.labService = labService;
        this.bedService = bedService;
        this.aiService = aiService;
        this.telemedicineService = telemedicineService;
    }

    @Transactional
    public synchronized Map<String, Object> ensureJudgeDemoData(String ipAddress, String userAgent) {
        if (!demoEnabled) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_DEMO_DISABLED", "Demo provisioning is disabled");
        }

        final String docEmail = "demo.doctor@medcore.in";
        final String docPass = "DemoDoc@2026";
        final String patEmail = "demo.patient@medcore.in";
        final String patPass = "DemoPat@2026";
        final String nurseEmail = "demo.nurse@medcore.in";
        final String nursePass = "DemoNurse@2026";
        final String adminEmail = "demo.admin@medcore.in";
        final String adminPass = "DemoAdmin@2026";

        boolean alreadySeeded = userRepository.existsByEmailIgnoreCase(docEmail)
                && userRepository.existsByEmailIgnoreCase(patEmail)
                && userRepository.existsByEmailIgnoreCase(nurseEmail)
                && userRepository.existsByEmailIgnoreCase(adminEmail);

        if (!alreadySeeded) {
            if (!userRepository.existsByEmailIgnoreCase(docEmail)) {
                authService.registerDoctor(new DoctorRegisterRequest(
                        "Arjun Mehta", docEmail, "+919800000101", docPass,
                        "Cardiology & Critical Care", "Cardiology", "TNMC-DEMO-2026",
                        "MBBS, MD, DM (Cardio)", new BigDecimal("650.00"), true, "en"
                ), ipAddress, userAgent);
            }
            if (!userRepository.existsByEmailIgnoreCase(nurseEmail)) {
                authService.registerNurse(new NurseRegisterRequest(
                        "Meera Krishnan", nurseEmail, "+919800000102", nursePass,
                        "Critical Care", "ICU", "TNNMC-DEMO-2026", "en"
                ), ipAddress, userAgent);
            }
            if (!userRepository.existsByEmailIgnoreCase(adminEmail)) {
                authService.registerAdmin(new AdminRegisterRequest(
                        "Suresh Menon", adminEmail, "+919800000103", adminPass, "en"
                ), ipAddress, userAgent);
            }
            if (!userRepository.existsByEmailIgnoreCase(patEmail)) {
                authService.registerPatient(new PatientRegisterRequest(
                        "Kavya Sundaram", patEmail, "+919800000104", patPass,
                        LocalDate.of(1994, 6, 18), "FEMALE", "O+",
                        "22 Sardar Patel Rd, Guindy, Chennai",
                        "Sundaram R", "+919800000105",
                        "Penicillin", "Mild Hypertension", true, "en"
                ), ipAddress, userAgent);
            }

            User docUser = userRepository.findByEmailIgnoreCase(docEmail).orElseThrow();
            User patUser = userRepository.findByEmailIgnoreCase(patEmail).orElseThrow();
            User nurseUser = userRepository.findByEmailIgnoreCase(nurseEmail).orElseThrow();
            User adminUser = userRepository.findByEmailIgnoreCase(adminEmail).orElseThrow();

            Doctor doctor = doctorRepository.findByUserId(docUser.getId()).orElseThrow();
            Patient patient = patientRepository.findByUserId(patUser.getId()).orElseThrow();
            Nurse nurse = nurseRepository.findByUserId(nurseUser.getId()).orElseThrow();

            // Book appointment (creates consent + consultation invoice)
            var appt = patientService.bookAppointment(patient, new BookAppointmentRequest(
                    doctor.getId(),
                    Instant.now().plus(1, ChronoUnit.DAYS),
                    "Follow-up cardiac & blood pressure checkup",
                    "URGENT"
            ), ipAddress);

            // Consultation & prescription
            doctorService.createConsultation(doctor, new CreateConsultationRequest(
                    patient.getId(), appt.id(),
                    "Intermittent palpitations and elevated BP",
                    "Stage 1 Hypertension – Stable on Monitoring",
                    "Continue Amlodipine 5mg OD, low-sodium diet, daily vitals tracking",
                    "IMPROVING", "BP 138/86, HR 82, SpO2 98%", false
            ), ipAddress);

            Medicine amlo = medicineRepository.findByMedicineCode("MED-004")
                    .orElseGet(() -> medicineRepository.findAll().get(0));
            doctorService.createPrescription(doctor, new CreatePrescriptionRequest(
                    patient.getId(), null,
                    "Take 1 tablet daily after breakfast; monitor BP.",
                    List.of(new PrescriptionLineRequest(amlo.getId(), "5 mg", "Once Daily", 30, 30, "Morning"))
            ), ipAddress);

            // Nurse assignment + vitals trend readings
            nurseService.assignNurseToPatient(new AssignNurseRequest(
                    nurse.getId(), patient.getId(),
                    "Vitals check every 4 hours & morning MAR",
                    "Monitor BP and SpO2 closely; escalate if SpO2 < 92%"
            ), adminUser, ipAddress);

            nurseService.recordVitalsAsNurse(nurse, new RecordVitalsRequest(
                    patient.getId(), 78, 132, 84, 98, new BigDecimal("36.8"), 16, "Baseline morning vitals"
            ), ipAddress);
            nurseService.recordVitalsAsNurse(nurse, new RecordVitalsRequest(
                    patient.getId(), 84, 138, 86, 97, new BigDecimal("36.9"), 17, "Post-walk check"
            ), ipAddress);

            // Lab test booking & sample collection
            LabTest cbc = labTestRepository.findByTestCode("LAB-CBC")
                    .orElseGet(() -> labTestRepository.findAll().get(0));
            labService.bookTest(new BookLabTestRequest(patient.getId(), cbc.getId(), doctor.getId(), null), doctor.getUser(), ipAddress);

            // AI advisory record
            aiService.generateAdvisoryAnalysis(doctor, new AiAnalyzeRequest(patient.getId(), "RISK_ANALYSIS"), ipAddress);

            // Telemedicine scheduled session
            telemedicineService.scheduleSession(new CreateTelemedicineRequest(
                    doctor.getId(), patient.getId(), null, Instant.now().plus(4, ChronoUnit.HOURS)
            ), patUser, patient, ipAddress);

            // Admit a demo bed? Keep patient outpatient or reserve an emergency case bed via dispatch
            var emCase = emergencyService.registerEmergency(new RegisterEmergencyRequest(
                    null, "Ramesh Natarajan", "+919800000199", 64, "B+",
                    "Acute chest discomfort & diaphoresis",
                    138, 84, 88, new BigDecimal("37.4"), "VERBAL",
                    true, false, true, doctor.getId()
            ), docUser, ipAddress);

            HospitalBed emgBed = bedRepository.findByWardTypeAndStatusOrderByBedCodeAsc("EMERGENCY", "AVAILABLE")
                    .stream().findFirst().orElse(null);
            dispatchService.coordinateResponse(new EmergencyDispatchRequest(
                    emCase.id(), doctor.getId(), emgBed != null ? emgBed.getId() : null,
                    "AMB-CHN-108", 6, "EN_ROUTE", "L3_CRITICAL_ESCALATION",
                    "108 Ambulance inbound with cardiac telemetry"
            ), docUser, ipAddress);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("status", "READY");
        out.put("accounts", Map.of(
                "PATIENT", Map.of("email", patEmail, "password", patPass, "portal", "PATIENT"),
                "DOCTOR", Map.of("email", docEmail, "password", docPass, "portal", "DOCTOR"),
                "NURSE", Map.of("email", nurseEmail, "password", nursePass, "portal", "NURSE"),
                "ADMIN", Map.of("email", adminEmail, "password", adminPass, "portal", "ADMIN")
        ));
        return out;
    }
}
