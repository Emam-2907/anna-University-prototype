package com.medcore.dhms.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public class BillingDtos {

    public record ChargeItemInput(
            @NotBlank @Pattern(regexp = "CONSULTATION|TEST|MEDICINE|ROOM|OTHER") String category,
            @NotBlank @Size(min = 2, max = 255) String description,
            @Min(1) @Max(1000) int quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitAmount
    ) {}

    public record CreateInvoiceRequest(
            @NotNull Long patientId,
            Long appointmentId,
            @NotEmpty @Valid List<ChargeItemInput> items,
            @Size(max = 500) String chargeNotes
    ) {}

    public record AddChargeItemRequest(
            @NotBlank @Pattern(regexp = "CONSULTATION|TEST|MEDICINE|ROOM|OTHER") String category,
            @NotBlank @Size(min = 2, max = 255) String description,
            @Min(1) @Max(1000) int quantity,
            @NotNull @DecimalMin("0.00") BigDecimal unitAmount
    ) {}

    public record RecordPaymentRequest(
            @NotNull Long billingId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Pattern(regexp = "UPI|CARD|NET_BANKING|CASH|INSURANCE") String paymentMethod,
            @Size(max = 100) String transactionReference,
            @Size(max = 255) String notes
    ) {}

    public record BillingItemView(
            Long id,
            String category,
            String description,
            int quantity,
            BigDecimal unitAmount,
            BigDecimal lineTotal
    ) {}

    public record BillingView(
            Long id,
            String invoiceNumber,
            Long patientId,
            String patientUid,
            String patientName,
            BigDecimal consultationFee,
            BigDecimal testCharges,
            BigDecimal medicineCharges,
            BigDecimal roomCharges,
            BigDecimal otherCharges,
            BigDecimal totalAmount,
            BigDecimal paidAmount,
            BigDecimal remainingAmount,
            String status,
            String chargeNotes,
            Instant issuedAt,
            List<BillingItemView> items
    ) {}

    public record PaymentView(
            Long id,
            String receiptNumber,
            Long billingId,
            String invoiceNumber,
            BigDecimal amount,
            String paymentMethod,
            String transactionReference,
            String status,
            Instant paidAt,
            String notes
    ) {}
}
