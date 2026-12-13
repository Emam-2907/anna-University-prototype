package com.medcore.dhms.controller;

import com.medcore.dhms.dto.BillingDtos.*;
import com.medcore.dhms.entity.AuditLog;
import com.medcore.dhms.entity.Patient;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.repository.AuditLogRepository;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.BillingService;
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

    public BillingController(
            BillingService billingService,
            SecurityUtils securityUtils,
            AuditLogRepository auditLogRepository) {
        this.billingService = billingService;
        this.securityUtils = securityUtils;
        this.auditLogRepository = auditLogRepository;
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
        return ResponseEntity.ok(billingService.getAllHospitalBills());
    }

    @PostMapping("/hospital/invoices")
    public ResponseEntity<BillingView> createInvoice(
            @Valid @RequestBody CreateInvoiceRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(billingService.createInvoice(request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @PostMapping("/hospital/invoices/{billingId}/charges")
    public ResponseEntity<BillingView> addCharge(
            @PathVariable Long billingId,
            @Valid @RequestBody AddChargeItemRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.ok(billingService.addChargeToInvoice(billingId, request, actor, SecurityUtils.extractClientIp(httpReq)));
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
