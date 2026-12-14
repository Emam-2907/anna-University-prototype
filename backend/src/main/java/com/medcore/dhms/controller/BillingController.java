package com.medcore.dhms.controller;

import com.medcore.dhms.dto.BillingDtos.*;
import com.medcore.dhms.entity.AuditLog;
import com.medcore.dhms.entity.Doctor;
import com.medcore.dhms.entity.Patient;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.AuditLogRepository;
import com.medcore.dhms.repository.BillingRepository;
import com.medcore.dhms.repository.DoctorRepository;
import com.medcore.dhms.repository.PatientRepository;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.BillingService;
import com.medcore.dhms.service.DoctorService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/billing")
public class BillingController {

    private final BillingService billingService;
    private final SecurityUtils securityUtils;
    private final AuditLogRepository auditLogRepository;
    private final DoctorRepository doctorRepository;
    private final PatientRepository patientRepository;
    private final BillingRepository billingRepository;
    private final DoctorService doctorService;

    public BillingController(
            BillingService billingService,
            SecurityUtils securityUtils,
            AuditLogRepository auditLogRepository,
            DoctorRepository doctorRepository,
            PatientRepository patientRepository,
            BillingRepository billingRepository,
            DoctorService doctorService) {
        this.billingService = billingService;
        this.securityUtils = securityUtils;
        this.auditLogRepository = auditLogRepository;
        this.doctorRepository = doctorRepository;
        this.patientRepository = patientRepository;
        this.billingRepository = billingRepository;
        this.doctorService = doctorService;
    }

    @GetMapping("/patient/overview")
    public ResponseEntity<Map<String, Object>> getPatientOverview() {
        Patient patient = securityUtils.getCurrentPatient();
        List<BillingView> bills = billingService.getPatientBills(patient.getId());
        List<PaymentView> payments = billingService.getPatientPayments(patient.getId());

        BigDecimal totalBilled = bills.stream().map(BillingView::totalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalPaid = bills.stream().map(BillingView::paidAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalPending = bills.stream().map(BillingView::remainingAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("totalBilled", totalBilled);
        summary.put("paidAmount", totalPaid);
        summary.put("pendingAmount", totalPending);
        summary.put("bills", bills);
        summary.put("payments", payments);
        return ResponseEntity.ok(summary);
    }

    @PostMapping("/patient/pay")
    public ResponseEntity<PaymentView> payAsPatient(
            @Valid @RequestBody RecordPaymentRequest request,
            HttpServletRequest httpReq) {
        Patient patient = securityUtils.getCurrentPatient();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(billingService.recordPayment(request, patient.getUser(), patient, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/hospital/invoices")
    public ResponseEntity<List<BillingView>> getAllInvoices() {
        User actor = securityUtils.getCurrentUser();
        List<BillingView> all = billingService.getAllHospitalBills();
        if ("ROLE_DOCTOR".equals(actor.getRole().getName())) {
            Doctor doc = doctorRepository.findByUserId(actor.getId())
                    .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Doctor profile required"));
            return ResponseEntity.ok(all.stream()
                    .filter(b -> patientRepository.findById(b.patientId())
                            .map(p -> doctorService.isDoctorAuthorizedForPatient(doc, p))
                            .orElse(false))
                    .toList());
        }
        return ResponseEntity.ok(all);
    }

    @PostMapping("/hospital/invoices")
    public ResponseEntity<BillingView> createInvoice(
            @Valid @RequestBody CreateInvoiceRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        String ip = SecurityUtils.extractClientIp(httpReq);
        if ("ROLE_DOCTOR".equals(actor.getRole().getName())) {
            Doctor doc = securityUtils.getCurrentDoctor();
            doctorService.requireAuthorizedPatient(doc, request.patientId(), ip);
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(billingService.createInvoice(request, actor, ip));
    }

    @PostMapping("/hospital/invoices/{billingId}/charges")
    public ResponseEntity<BillingView> addCharge(
            @PathVariable Long billingId,
            @Valid @RequestBody AddChargeItemRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        String ip = SecurityUtils.extractClientIp(httpReq);
        if ("ROLE_DOCTOR".equals(actor.getRole().getName())) {
            Doctor doc = securityUtils.getCurrentDoctor();
            var billing = billingRepository.findById(billingId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_INVOICE_NOT_FOUND", "Invoice not found"));
            doctorService.requireAuthorizedPatient(doc, billing.getPatient().getId(), ip);
        }
        return ResponseEntity.ok(billingService.addChargeToInvoice(billingId, request, actor, ip));
    }

    @PostMapping("/hospital/payments")
    public ResponseEntity<PaymentView> recordHospitalPayment(
            @Valid @RequestBody RecordPaymentRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(billingService.recordPayment(request, actor, null, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/hospital/audit-logs")
    public ResponseEntity<List<AuditLog>> getBillingAuditLogs() {
        return ResponseEntity.ok(auditLogRepository.findTop50ByOrderByCreatedAtDesc());
    }
}
