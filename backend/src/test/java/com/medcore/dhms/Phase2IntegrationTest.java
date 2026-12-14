package com.medcore.dhms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medcore.dhms.dto.AuthDtos.AdminRegisterRequest;
import com.medcore.dhms.security.TotpMfaService;
import com.medcore.dhms.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("localtest")
class Phase2IntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TotpMfaService totpMfaService;

    @Autowired
    private AuthService authService;

    @Test
    void fullPhase2EcosystemWorkflowsAndSecurity() throws Exception {
        // 1. Register Doctor, Nurse, Admin, and Patient
        String docToken = registerAndGetToken("/api/auth/register/doctor", """
                {
                  "fullName": "Vikram Rao",
                  "email": "vikram.rao@medcore.in",
                  "phone": "+919700000001",
                  "password": "DocSecurePassword1!",
                  "specialization": "Pulmonology",
                  "department": "Critical Care",
                  "licenseNumber": "TNMC-P2-1001",
                  "qualification": "MBBS, MD",
                  "consultationFee": 800.00,
                  "emergencyDuty": true,
                  "preferredLanguage": "en"
                }
                """);

        String nurseToken = registerAndGetToken("/api/auth/register/nurse", """
                {
                  "fullName": "Meera Krishnan",
                  "email": "meera.k@medcore.in",
                  "phone": "+919700000002",
                  "password": "NurseSecurePassword1!",
                  "department": "Critical Care",
                  "wardAssigned": "ICU",
                  "licenseNumber": "TNNMC-P2-2001",
                  "preferredLanguage": "ta"
                }
                """);

        // Verify unauthenticated /api/auth/register/admin is blocked (401)
        mockMvc.perform(post("/api/auth/register/admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Unauthorized Admin",
                                  "email": "unauth.admin@medcore.in",
                                  "phone": "+919700000099",
                                  "password": "AdminSecurePassword1!",
                                  "preferredLanguage": "en"
                                }
                                """))
                .andExpect(status().isUnauthorized());

        String adminToken = authService.registerAdmin(new AdminRegisterRequest(
                "Suresh Menon", "admin.menon@medcore.in", "+919700000003", "AdminSecurePassword1!", "ml"
        ), "127.0.0.1", "IntegrationTest").token();

        String patToken = registerAndGetToken("/api/auth/register/patient", """
                {
                  "fullName": "Deepak Verma",
                  "email": "deepak.v@example.in",
                  "phone": "+919700000004",
                  "password": "PatientSecurePassword1!",
                  "dateOfBirth": "1985-08-10",
                  "gender": "MALE",
                  "bloodGroup": "B+",
                  "address": "45 Velachery Main Rd, Chennai",
                  "emergencyContactName": "Anita Verma",
                  "emergencyContactPhone": "+919700000005",
                  "allergies": "Penicillin",
                  "chronicConditions": "Asthma",
                  "privacyConsentAccepted": true,
                  "preferredLanguage": "hi"
                }
                """);

        // 2. Test TOTP MFA Enrollment & Login Enforcement on Admin
        MvcResult mfaSetup = mockMvc.perform(post("/api/auth/mfa/setup")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String secret = objectMapper.readTree(mfaSetup.getResponse().getContentAsString()).get("secret").asText();
        String validCode = totpMfaService.generateCurrentCode(secret);

        mockMvc.perform(post("/api/auth/mfa/enable")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"totpCode":"%s"}
                                """.formatted(validCode)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(true));

        // Login without MFA code must be rejected with ERR_MFA_REQUIRED
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin.menon@medcore.in","password":"AdminSecurePassword1!","portal":"ADMIN"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("ERR_MFA_REQUIRED"));

        // Login with valid MFA code succeeds
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin.menon@medcore.in","password":"AdminSecurePassword1!","portal":"ADMIN","totpCode":"%s"}
                                """.formatted(totpMfaService.generateCurrentCode(secret))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mfaEnabled").value(true));

        // Resolve IDs from Admin analytics & patient dashboard
        JsonNode analytics = objectMapper.readTree(mockMvc.perform(get("/api/admin/analytics")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        Long patientId = null;
        for (JsonNode p : analytics.get("patientsList")) {
            if ("deepak.v@example.in".equals(p.get("user").get("email").asText())) {
                patientId = p.get("id").asLong();
                break;
            }
        }
        assertThat(patientId).isNotNull();

        Long nurseId = null;
        for (JsonNode n : analytics.get("nursesList")) {
            if ("meera.k@medcore.in".equals(n.get("user").get("email").asText())) {
                nurseId = n.get("id").asLong();
                break;
            }
        }
        assertThat(nurseId).isNotNull();

        Long doctorId = null;
        JsonNode docsArr = objectMapper.readTree(mockMvc.perform(get("/api/public/doctors"))
                .andReturn().getResponse().getContentAsString());
        for (JsonNode d : docsArr) {
            if ("Vikram Rao".equals(d.get("fullName").asText())) {
                doctorId = d.get("doctorId").asLong();
                break;
            }
        }
        assertThat(doctorId).isNotNull();

        // 3. Nurse Assignment -> Vitals Monitoring (Critical SpO2 Alert) -> MAR
        // Before assignment, nurse cannot record vitals for unassigned patient
        mockMvc.perform(post("/api/nurse/vitals")
                        .header("Authorization", "Bearer " + nurseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":%d,"heartRate":82,"systolicBp":120,"diastolicBp":80,"spo2":98,"temperatureC":36.8}
                                """.formatted(patientId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/admin/nurse-assignments")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nurseId":%d,"patientId":%d,"careSchedule":"Vitals q2h","doctorInstructions":"Monitor SpO2 closely"}
                                """.formatted(nurseId, patientId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/nurse/vitals")
                        .header("Authorization", "Bearer " + nurseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":%d,"heartRate":140,"systolicBp":84,"diastolicBp":54,"spo2":86,"temperatureC":39.1,"notes":"Acute hypoxia"}
                                """.formatted(patientId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.critical").value(true));

        mockMvc.perform(get("/api/monitoring/my")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerts[?(@.severity == 'CRITICAL')]").isNotEmpty());

        // 4. Book appointment so doctor has consent & prescribe Amoxicillin (triggers AI conflict check!)
        mockMvc.perform(post("/api/patient/appointments")
                        .header("Authorization", "Bearer " + patToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doctorId":%d,"scheduledAt":"%s","reason":"Wheezing and fever","priorityLevel":"URGENT"}
                                """.formatted(doctorId, Instant.now().plus(1, ChronoUnit.DAYS).toString())))
                .andExpect(status().isCreated());

        JsonNode meds = objectMapper.readTree(mockMvc.perform(get("/api/public/medicines"))
                .andReturn().getResponse().getContentAsString());
        Long amoxId = null;
        for (JsonNode m : meds) {
            if ("MED-002".equals(m.get("medicineCode").asText())) {
                amoxId = m.get("id").asLong();
                break;
            }
        }
        assertThat(amoxId).isNotNull();

        MvcResult rxRes = mockMvc.perform(post("/api/doctor/prescriptions")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":%d,"instructions":"Review allergy","items":[{"medicineId":%d,"dosage":"1 tab","frequency":"BD","durationDays":5,"quantity":10}]}
                                """.formatted(patientId, amoxId)))
                .andExpect(status().isCreated())
                .andReturn();
        Long rxId = objectMapper.readTree(rxRes.getResponse().getContentAsString()).get("id").asLong();

        // Nurse logs MAR
        mockMvc.perform(post("/api/nurse/mar")
                        .header("Authorization", "Bearer " + nurseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":%d,"prescriptionId":%d,"medicineId":%d,"dosageGiven":"Held due to allergy","route":"ORAL","status":"HELD","clinicalNotes":"Penicillin allergy flagged"}
                                """.formatted(patientId, rxId, amoxId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("HELD"));

        // 5. AI-Assisted Clinical Support detects conflict and requires Doctor Approval
        MvcResult aiRes = mockMvc.perform(post("/api/ai/analyze")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":%d,"analysisType":"MEDICATION_CONFLICT"}
                                """.formatted(patientId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.advisoryOnly").value(true))
                .andExpect(jsonPath("$.approvalStatus").value("PENDING_DOCTOR_REVIEW"))
                .andExpect(jsonPath("$.riskLevel").value("CRITICAL"))
                .andReturn();
        Long aiId = objectMapper.readTree(aiRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/ai/records/" + aiId + "/review")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"approvalStatus":"APPROVED_BY_DOCTOR","doctorNotes":"Switching antibiotic due to Penicillin allergy"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalStatus").value("APPROVED_BY_DOCTOR"));

        // 6. Bed Management (Admit -> Prevent duplicate allocation -> Discharge -> Room Billing)
        JsonNode bedOverview = objectMapper.readTree(mockMvc.perform(get("/api/beds")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        Long bedId = bedOverview.get("beds").get(0).get("id").asLong();

        MvcResult admRes = mockMvc.perform(post("/api/beds/admit")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":%d,"bedId":%d,"admittingDoctorId":%d,"admissionType":"ICU_TRANSFER","reason":"Hypoxia monitoring"}
                                """.formatted(patientId, bedId, doctorId)))
                .andExpect(status().isCreated())
                .andReturn();
        Long admissionId = objectMapper.readTree(admRes.getResponse().getContentAsString()).get("id").asLong();

        // Discharge frees bed and calculates room charge
        mockMvc.perform(post("/api/beds/admissions/" + admissionId + "/discharge")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dischargeSummary":"Stabilized","followUpInstructions":"Review in 7 days","roomDaysOverride":2}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roomDays").value(2));

        // 7. Laboratory Management + Secure Document Upload & Download
        Long labTestId = objectMapper.readTree(mockMvc.perform(get("/api/lab/catalog")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get(0).get("id").asLong();

        MvcResult labBook = mockMvc.perform(post("/api/lab/reports")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId":%d,"labTestId":%d}
                                """.formatted(patientId, labTestId)))
                .andExpect(status().isCreated())
                .andReturn();
        Long labReportId = objectMapper.readTree(labBook.getResponse().getContentAsString()).get("id").asLong();

        MockMultipartFile pdf = new MockMultipartFile("file", "cbc-report.txt", "text/plain",
                "WBC 9.2, Hb 13.8".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/lab/reports/" + labReportId + "/upload")
                        .file(pdf)
                        .param("resultSummary", "Within normal hematology range")
                        .param("abnormalityFlag", "NORMAL")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UPLOADED"));

        mockMvc.perform(put("/api/lab/reports/" + labReportId + "/review")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"abnormalityFlag":"NORMAL","doctorReviewNotes":"Cleared"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DOCTOR_REVIEWED"));

        mockMvc.perform(get("/api/lab/reports/" + labReportId + "/document")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isOk())
                .andExpect(content().string("WBC 9.2, Hb 13.8"));

        // 8. Pharmacy Dispense
        mockMvc.perform(post("/api/pharmacy/dispense")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"prescriptionId":%d,"notes":"Verified pharmacist dispense"}
                                """.formatted(rxId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISPENSED"));

        // 9. Telemedicine WebRTC Signaling Workflow
        MvcResult tmRes = mockMvc.perform(post("/api/telemedicine/sessions")
                        .header("Authorization", "Bearer " + patToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doctorId":%d,"scheduledAt":"%s"}
                                """.formatted(doctorId, Instant.now().plus(2, ChronoUnit.HOURS).toString())))
                .andExpect(status().isCreated())
                .andReturn();
        Long tmId = objectMapper.readTree(tmRes.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(put("/api/telemedicine/sessions/" + tmId + "/signal")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"offerSdp":"v=0 o=- 123 2 IN IP4 127.0.0.1","status":"IN_CALL"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_CALL"));

        mockMvc.perform(post("/api/telemedicine/sessions/" + tmId + "/complete")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"consultationNotes":"Patient breathing comfortably on follow-up"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // 10. Verify Admin Analytics live counts & Patient Medical Record Access History
        mockMvc.perform(get("/api/admin/analytics")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAdmissions").value(1))
                .andExpect(jsonPath("$.totalDischarges").value(1))
                .andExpect(jsonPath("$.laboratory.reviewed").value(1));

        mockMvc.perform(get("/api/patient/access-history")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").exists());

        // 11. Verify Judge Demo Bootstrap (idempotent)
        mockMvc.perform(post("/api/public/demo-bootstrap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.accounts.PATIENT.email").value("demo.patient@medcore.in"))
                .andExpect(jsonPath("$.accounts.DOCTOR.email").value("demo.doctor@medcore.in"));

        mockMvc.perform(post("/api/public/demo-bootstrap"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
    }

    private String registerAndGetToken(String endpoint, String body) throws Exception {
        MvcResult res = mockMvc.perform(post(endpoint)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }
}
