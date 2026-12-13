package com.medcore.dhms;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.repository.AuditLogRepository;
import com.medcore.dhms.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("localtest")
class DhmsIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void fullPhase1WorkflowSecurityConsentBillingAndEmergency() throws Exception {
        // 1. Register Doctor
        String docRegJson = """
                {
                  "fullName": "Arjun Mehta",
                  "email": "arjun.mehta@medcore.in",
                  "phone": "+919876543210",
                  "password": "DoctorPassword123!",
                  "specialization": "Cardiology",
                  "department": "Cardiology",
                  "licenseNumber": "TNMC-2026-9911",
                  "qualification": "MBBS, MD, DM",
                  "consultationFee": 750.00,
                  "emergencyDuty": true,
                  "preferredLanguage": "ta"
                }
                """;
        MvcResult docRes = mockMvc.perform(post("/api/auth/register/doctor")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(docRegJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ROLE_DOCTOR"))
                .andReturn();

        JsonNode docAuth = objectMapper.readTree(docRes.getResponse().getContentAsString());
        String docToken = docAuth.get("token").asText();

        // Verify password is BCrypt hashed, never plaintext
        User docUser = userRepository.findByEmailIgnoreCase("arjun.mehta@medcore.in").orElseThrow();
        assertThat(docUser.getPasswordHash()).startsWith("$2");
        assertThat(docUser.getPasswordHash()).doesNotContain("DoctorPassword123!");

        // 2. Register Patient
        String patRegJson = """
                {
                  "fullName": "Kavya Sundaram",
                  "email": "kavya.s@example.in",
                  "phone": "+919123456780",
                  "password": "PatientPassword123!",
                  "dateOfBirth": "1996-05-14",
                  "gender": "FEMALE",
                  "bloodGroup": "O+",
                  "address": "14 Guindy Main Road, Chennai",
                  "emergencyContactName": "Sundaram R",
                  "emergencyContactPhone": "+919123456781",
                  "allergies": "Penicillin",
                  "chronicConditions": "Mild Hypertension",
                  "privacyConsentAccepted": true,
                  "preferredLanguage": "en"
                }
                """;
        MvcResult patRes = mockMvc.perform(post("/api/auth/register/patient")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patRegJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ROLE_PATIENT"))
                .andReturn();

        JsonNode patAuth = objectMapper.readTree(patRes.getResponse().getContentAsString());
        String patToken = patAuth.get("token").asText();

        // 3. Enforce strict portal & RBAC isolation
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"kavya.s@example.in","password":"PatientPassword123!","portal":"DOCTOR"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ERR_PORTAL_ROLE_MISMATCH"));

        mockMvc.perform(get("/api/doctor/dashboard")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/patient/dashboard")
                        .header("Authorization", "Bearer " + docToken))
                .andExpect(status().isForbidden());

        // 4. Patient discovers doctors and books appointment (auto-creates consultation bill + consent)
        MvcResult docsListRes = mockMvc.perform(get("/api/public/doctors"))
                .andExpect(status().isOk())
                .andReturn();
        Long doctorId = objectMapper.readTree(docsListRes.getResponse().getContentAsString()).get(0).get("doctorId").asLong();

        String futureIso = Instant.now().plus(2, ChronoUnit.DAYS).toString();
        mockMvc.perform(post("/api/patient/appointments")
                        .header("Authorization", "Bearer " + patToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doctorId": %d, "scheduledAt": "%s", "reason": "Chest tightness evaluation", "priorityLevel": "URGENT"}
                                """.formatted(doctorId, futureIso)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.department").value("Cardiology"));

        // 5. Doctor views authorized patient list and dossier
        MvcResult docDashRes = mockMvc.perform(get("/api/doctor/dashboard")
                        .header("Authorization", "Bearer " + docToken))
                .andExpect(status().isOk())
                .andReturn();
        Long patientId = objectMapper.readTree(docDashRes.getResponse().getContentAsString())
                .get("patients").get(0).get("patientId").asLong();

        mockMvc.perform(get("/api/doctor/patients/" + patientId + "/dossier")
                        .header("Authorization", "Bearer " + docToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profile.bloodGroup").value("O+"));

        // 6. Doctor records consultation, prescription (with medicine from catalog), and recommends test
        mockMvc.perform(post("/api/doctor/consultations")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientId": %d,
                                  "chiefComplaint": "Intermittent chest discomfort",
                                  "diagnosis": "Essential Hypertension - Stage 1",
                                  "treatmentPlan": "Start low-dose Amlodipine and monitor BP twice daily",
                                  "treatmentProgress": "MONITORING",
                                  "vitalsSummary": "BP 148/92, HR 84, SpO2 98%%",
                                  "clinicalAttentionRequired": true
                                }
                                """.formatted(patientId)))
                .andExpect(status().isCreated());

        MvcResult medsRes = mockMvc.perform(get("/api/public/medicines"))
                .andExpect(status().isOk())
                .andReturn();
        Long medId = objectMapper.readTree(medsRes.getResponse().getContentAsString()).get(0).get("id").asLong();

        mockMvc.perform(post("/api/doctor/prescriptions")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientId": %d,
                                  "instructions": "Take after breakfast",
                                  "items": [{"medicineId": %d, "dosage": "1 tab", "frequency": "OD", "durationDays": 10, "quantity": 10}]
                                }
                                """.formatted(patientId, medId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/doctor/reports")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"patientId": %d, "testName": "12-Lead ECG", "testCategory": "CARDIOLOGY", "recommendationNotes": "Baseline rhythm check"}
                                """.formatted(patientId)))
                .andExpect(status().isCreated());

        // 7. Verify Transparent Billing calculation & payment
        MvcResult billRes = mockMvc.perform(get("/api/billing/patient/overview")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode billOverview = objectMapper.readTree(billRes.getResponse().getContentAsString());
        Long billingId = billOverview.get("bills").get(0).get("id").asLong();
        double totalBilled = billOverview.get("totalBilled").asDouble();
        assertThat(totalBilled).isGreaterThan(750.0);

        // Add room charge via hospital billing endpoint
        mockMvc.perform(post("/api/billing/hospital/invoices/" + billingId + "/charges")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category":"ROOM","description":"Daycare Observation Bed","quantity":1,"unitAmount":500.00}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomCharges").value(500.0));

        // Patient makes partial payment
        mockMvc.perform(post("/api/billing/patient/pay")
                        .header("Authorization", "Bearer " + patToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"billingId": %d, "amount": 500.00, "paymentMethod": "UPI", "transactionReference": "UPI-TEST-01"}
                                """.formatted(billingId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SUCCESS"));

        // 8. Patient revokes consent -> Doctor is immediately blocked from dossier access
        mockMvc.perform(post("/api/patient/consents")
                        .header("Authorization", "Bearer " + patToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"doctorId": %d, "granted": false, "notes": "Privacy check"}
                                """.formatted(doctorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.granted").value(false));

        mockMvc.perform(get("/api/doctor/patients/" + patientId + "/dossier")
                        .header("Authorization", "Bearer " + docToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ERR_CONSENT_REQUIRED"));

        // 9. Emergency Registration & Triage Scoring
        mockMvc.perform(post("/api/emergency/cases")
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "patientName": "Ramesh Kumar",
                                  "contactPhone": "+919000011111",
                                  "age": 66,
                                  "bloodGroup": "B+",
                                  "symptoms": "Severe chest pain and breathlessness",
                                  "heartRate": 144,
                                  "systolicBp": 80,
                                  "spo2": 85,
                                  "temperatureC": 37.4,
                                  "consciousnessLevel": "PAIN",
                                  "chestPain": true,
                                  "severeBleeding": false,
                                  "respiratoryDistress": true
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.severityLevel").value("CRITICAL"));

        // 10. Integration Health Check
        mockMvc.perform(get("/api/integrations/status")
                        .header("Authorization", "Bearer " + docToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").exists());

        // 11. Forgot Password + Reset + Session Logout Revocation
        MvcResult forgotRes = mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"kavya.s@example.in"}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        String resetToken = objectMapper.readTree(forgotRes.getResponse().getContentAsString()).get("resetToken").asText();

        mockMvc.perform(post("/api/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resetToken":"%s","newPassword":"NewPatientPassword123!"}
                                """.formatted(resetToken)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/logout")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isOk());

        // Revoked token must now return 401
        mockMvc.perform(get("/api/patient/dashboard")
                        .header("Authorization", "Bearer " + patToken))
                .andExpect(status().isUnauthorized());

        assertThat(auditLogRepository.count()).isGreaterThanOrEqualTo(8);
    }
}
