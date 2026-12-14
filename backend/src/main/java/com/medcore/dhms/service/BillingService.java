package com.medcore.dhms.service;

import com.medcore.dhms.dto.BillingDtos.*;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Year;
import java.util.List;
import java.util.UUID;

@Service
public class BillingService {

    private final BillingRepository billingRepository;
    private final PaymentRepository paymentRepository;
    private final PatientRepository patientRepository;
    private final AppointmentRepository appointmentRepository;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public BillingService(
            BillingRepository billingRepository,
            PaymentRepository paymentRepository,
            PatientRepository patientRepository,
            AppointmentRepository appointmentRepository,
            AuditLogService auditLogService,
            NotificationService notificationService) {
        this.billingRepository = billingRepository;
        this.paymentRepository = paymentRepository;
        this.patientRepository = patientRepository;
        this.appointmentRepository = appointmentRepository;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    @Transactional
    public BillingView createInvoice(CreateInvoiceRequest req, User actor, String ipAddress) {
        Patient patient = patientRepository.findById(req.patientId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_PATIENT_NOT_FOUND", "Patient not found"));

        Billing billing = new Billing();
        billing.setInvoiceNumber("INV-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        billing.setPatient(patient);
        billing.setChargeNotes(req.chargeNotes());

        if (req.appointmentId() != null) {
            Appointment appt = appointmentRepository.findById(req.appointmentId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_APPOINTMENT_NOT_FOUND", "Appointment not found"));
            billing.setAppointment(appt);
        }

        for (ChargeItemInput input : req.items()) {
            addChargeLineInternal(billing, input.category(), input.description(), input.quantity(), input.unitAmount(), actor.getId());
        }
        billing.recalculateTotals();
        billing = billingRepository.save(billing);

        auditLogService.record(actor, "BILLING_INVOICE_CREATED", "BILLING", billing.getInvoiceNumber(),
                "Created invoice total=" + billing.getTotalAmount() + " for patient=" + patient.getPatientUid(), ipAddress);

        notificationService.notifyUser(
                patient.getUser(), "BILLING", "INFO",
                "New Hospital Invoice Issued",
                "Invoice " + billing.getInvoiceNumber() + " for INR " + billing.getTotalAmount() + " is ready for review.",
                "BILLING", billing.getId());

        return toView(billing);
    }

    @Transactional
    public BillingView addChargeToInvoice(Long billingId, AddChargeItemRequest req, User actor, String ipAddress) {
        Billing billing = billingRepository.findByIdForUpdate(billingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_INVOICE_NOT_FOUND", "Invoice not found"));

        addChargeLineInternal(billing, req.category(), req.description(), req.quantity(), req.unitAmount(), actor.getId());
        billing.recalculateTotals();
        billing = billingRepository.save(billing);

        auditLogService.record(actor, "BILLING_CHARGE_ADDED", "BILLING", billing.getInvoiceNumber(),
                "Added " + req.category() + " (" + req.description() + ") qty=" + req.quantity()
                        + " unit=" + req.unitAmount() + "; newTotal=" + billing.getTotalAmount(), ipAddress);

        return toView(billing);
    }

    @Transactional
    public void ensureConsultationInvoice(Appointment appt, Doctor doctor, User actor, String ipAddress) {
        Billing billing = new Billing();
        billing.setInvoiceNumber("INV-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        billing.setPatient(appt.getPatient());
        billing.setAppointment(appt);
        billing.setChargeNotes("Automated transparent consultation billing for " + appt.getAppointmentCode());
        addChargeLineInternal(
                billing,
                "CONSULTATION",
                "Consultation with Dr. " + doctor.getUser().getFullName() + " (" + doctor.getSpecialization() + ")",
                1,
                doctor.getConsultationFee(),
                actor.getId()
        );
        billing.recalculateTotals();
        billing = billingRepository.save(billing);

        auditLogService.record(actor, "BILLING_INVOICE_CREATED", "BILLING", billing.getInvoiceNumber(),
                "Auto-generated consultation invoice total=" + billing.getTotalAmount(), ipAddress);
    }

    @Transactional
    public PaymentView recordPayment(RecordPaymentRequest req, User actor, Patient actingPatient, String ipAddress) {
        Billing billing = billingRepository.findByIdForUpdate(req.billingId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_INVOICE_NOT_FOUND", "Invoice not found"));

        if (actingPatient != null && !billing.getPatient().getId().equals(actingPatient.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Cannot pay another patient's invoice");
        }

        if (billing.getRemainingAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_ALREADY_PAID", "Invoice is already paid in full");
        }
        if (req.amount().compareTo(billing.getRemainingAmount()) > 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_OVERPAYMENT",
                    "Payment amount exceeds remaining balance of " + billing.getRemainingAmount());
        }

        Payment payment = new Payment();
        payment.setReceiptNumber("RCP-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        payment.setBilling(billing);
        payment.setPatient(billing.getPatient());
        payment.setAmount(req.amount());
        payment.setPaymentMethod(req.paymentMethod());
        payment.setTransactionReference(req.transactionReference() != null && !req.transactionReference().isBlank()
                ? req.transactionReference().trim()
                : "TXN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        payment.setStatus("SUCCESS");
        payment.setPaidAt(Instant.now());
        payment.setNotes(req.notes());
        payment = paymentRepository.save(payment);

        billing.setPaidAmount(billing.getPaidAmount().add(req.amount()));
        billing.recalculateTotals();
        billingRepository.save(billing);

        auditLogService.record(actor, "PAYMENT_RECORDED", "BILLING", billing.getInvoiceNumber(),
                "Payment receipt=" + payment.getReceiptNumber() + " amount=" + req.amount()
                        + " method=" + req.paymentMethod() + " remaining=" + billing.getRemainingAmount(), ipAddress);

        notificationService.notifyUser(
                billing.getPatient().getUser(), "PAYMENT", "INFO",
                "Payment Receipt " + payment.getReceiptNumber(),
                "Received INR " + payment.getAmount() + " against " + billing.getInvoiceNumber()
                        + ". Remaining balance: INR " + billing.getRemainingAmount(),
                "PAYMENT", payment.getId());

        return toPaymentView(payment);
    }

    @Transactional(readOnly = true)
    public List<BillingView> getPatientBills(Long patientId) {
        return billingRepository.findByPatientIdOrderByIssuedAtDesc(patientId).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PaymentView> getPatientPayments(Long patientId) {
        return paymentRepository.findByPatientIdOrderByPaidAtDesc(patientId).stream()
                .map(this::toPaymentView)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean hasPrescriptionCharges(Long patientId, String prescriptionCode) {
        if (prescriptionCode == null || prescriptionCode.isBlank()) return false;
        return billingRepository.findByPatientIdOrderByIssuedAtDesc(patientId).stream()
                .anyMatch(b -> (b.getChargeNotes() != null && b.getChargeNotes().contains(prescriptionCode))
                        || b.getItems().stream().anyMatch(i -> i.getDescription() != null && i.getDescription().contains(prescriptionCode)));
    }

    @Transactional(readOnly = true)
    public List<BillingView> getAllHospitalBills() {
        return billingRepository.findAll().stream()
                .sorted((a, b) -> b.getIssuedAt().compareTo(a.getIssuedAt()))
                .map(this::toView)
                .toList();
    }

    private void addChargeLineInternal(
            Billing billing, String category, String description, int quantity, BigDecimal unitAmount, Long authUserId) {
        BigDecimal lineTotal = unitAmount.multiply(BigDecimal.valueOf(quantity));
        BillingItem item = new BillingItem();
        item.setBilling(billing);
        item.setCategory(category);
        item.setDescription(description.trim());
        item.setQuantity(quantity);
        item.setUnitAmount(unitAmount);
        item.setLineTotal(lineTotal);
        item.setAuthorizedByUserId(authUserId);
        billing.getItems().add(item);

        switch (category) {
            case "CONSULTATION" -> billing.setConsultationFee(billing.getConsultationFee().add(lineTotal));
            case "TEST" -> billing.setTestCharges(billing.getTestCharges().add(lineTotal));
            case "MEDICINE" -> billing.setMedicineCharges(billing.getMedicineCharges().add(lineTotal));
            case "ROOM" -> billing.setRoomCharges(billing.getRoomCharges().add(lineTotal));
            default -> billing.setOtherCharges(billing.getOtherCharges().add(lineTotal));
        }
    }

    public BillingView toView(Billing b) {
        List<BillingItemView> items = b.getItems().stream()
                .map(i -> new BillingItemView(i.getId(), i.getCategory(), i.getDescription(), i.getQuantity(), i.getUnitAmount(), i.getLineTotal()))
                .toList();
        return new BillingView(
                b.getId(),
                b.getInvoiceNumber(),
                b.getPatient().getId(),
                b.getPatient().getPatientUid(),
                b.getPatient().getUser().getFullName(),
                b.getConsultationFee(),
                b.getTestCharges(),
                b.getMedicineCharges(),
                b.getRoomCharges(),
                b.getOtherCharges(),
                b.getTotalAmount(),
                b.getPaidAmount(),
                b.getRemainingAmount(),
                b.getStatus(),
                b.getChargeNotes(),
                b.getIssuedAt(),
                items
        );
    }

    private PaymentView toPaymentView(Payment p) {
        return new PaymentView(
                p.getId(),
                p.getReceiptNumber(),
                p.getBilling().getId(),
                p.getBilling().getInvoiceNumber(),
                p.getAmount(),
                p.getPaymentMethod(),
                p.getTransactionReference(),
                p.getStatus(),
                p.getPaidAt(),
                p.getNotes()
        );
    }
}
