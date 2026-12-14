package com.medcore.dhms.service;

import com.medcore.dhms.dto.BillingDtos.ChargeItemInput;
import com.medcore.dhms.dto.BillingDtos.CreateInvoiceRequest;
import com.medcore.dhms.dto.Phase2Dtos.DispensePrescriptionRequest;
import com.medcore.dhms.dto.Phase2Dtos.RestockInventoryRequest;
import com.medcore.dhms.entity.*;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Year;
import java.util.*;

@Service
public class PharmacyService {

    private final PharmacyInventoryRepository inventoryRepository;
    private final MedicineTransactionRepository transactionRepository;
    private final MedicineRepository medicineRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final UserRepository userRepository;
    private final BillingService billingService;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    public PharmacyService(
            PharmacyInventoryRepository inventoryRepository,
            MedicineTransactionRepository transactionRepository,
            MedicineRepository medicineRepository,
            PrescriptionRepository prescriptionRepository,
            UserRepository userRepository,
            BillingService billingService,
            NotificationService notificationService,
            AuditLogService auditLogService) {
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.medicineRepository = medicineRepository;
        this.prescriptionRepository = prescriptionRepository;
        this.userRepository = userRepository;
        this.billingService = billingService;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getInventoryOverview() {
        List<PharmacyInventory> items = inventoryRepository.findAllByOrderByExpiryDateAsc();
        LocalDate warnDate = LocalDate.now().plusDays(90);

        List<PharmacyInventory> lowStock = items.stream()
                .filter(i -> i.getStockQuantity() <= i.getReorderLevel())
                .toList();
        List<PharmacyInventory> expiringSoon = items.stream()
                .filter(i -> !i.getExpiryDate().isAfter(warnDate))
                .toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("inventory", items);
        out.put("lowStockAlerts", lowStock);
        out.put("expiringSoonAlerts", expiringSoon);
        out.put("transactions", transactionRepository.findTop100ByOrderByCreatedAtDesc());
        out.put("pendingPrescriptions", prescriptionRepository.findAll().stream()
                .filter(p -> "ACTIVE".equals(p.getStatus()))
                .toList());
        return out;
    }

    @Transactional
    public PharmacyInventory restock(RestockInventoryRequest req, User actor, String ipAddress) {
        Medicine med = medicineRepository.findById(req.medicineId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_MEDICINE_NOT_FOUND", "Medicine not found"));

        PharmacyInventory inv = inventoryRepository.findByBatchNumber(req.batchNumber().trim())
                .orElseGet(PharmacyInventory::new);

        if (inv.getId() == null) {
            inv.setMedicine(med);
            inv.setBatchNumber(req.batchNumber().trim());
            inv.setStockQuantity(req.quantity());
        } else {
            if (!inv.getMedicine().getId().equals(med.getId())) {
                throw new ApiException(HttpStatus.CONFLICT, "ERR_MISMATCH",
                        "Batch " + inv.getBatchNumber() + " belongs to " + inv.getMedicine().getBrandName());
            }
            inv.setStockQuantity(inv.getStockQuantity() + req.quantity());
        }
        inv.setCategory(req.category().trim());
        inv.setReorderLevel(req.reorderLevel());
        inv.setExpiryDate(req.expiryDate());
        inv.setSupplierName(req.supplierName().trim());
        inv = inventoryRepository.save(inv);

        MedicineTransaction tx = new MedicineTransaction();
        tx.setTransactionCode("PTX-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
        tx.setInventory(inv);
        tx.setMedicine(med);
        tx.setTransactionType("RESTOCK");
        tx.setQuantityDelta(req.quantity());
        tx.setUnitPrice(med.getUnitPrice());
        tx.setTotalAmount(med.getUnitPrice().multiply(BigDecimal.valueOf(req.quantity())));
        tx.setPerformedByUserId(actor.getId());
        tx.setNotes("Batch restocked from " + req.supplierName());
        transactionRepository.save(tx);

        auditLogService.record(actor, "PHARMACY_RESTOCK", "PHARMACY_INVENTORY", inv.getBatchNumber(),
                "Restocked +" + req.quantity() + " of " + med.getBrandName(), ipAddress);
        return inv;
    }

    @Transactional
    public Prescription dispensePrescription(DispensePrescriptionRequest req, User actor, String ipAddress) {
        Prescription rx = prescriptionRepository.findById(req.prescriptionId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Prescription not found"));

        if (!"ACTIVE".equals(rx.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "ERR_INVALID_RX_STATUS",
                    "Only ACTIVE prescriptions can be dispensed (current: " + rx.getStatus() + ")");
        }

        LocalDate today = LocalDate.now();
        List<ChargeItemInput> dispensedCharges = new ArrayList<>();

        for (PrescriptionItem line : rx.getItems()) {
            Medicine med = line.getMedicine();
            List<PharmacyInventory> batches = inventoryRepository.findAvailableBatchesForUpdate(med.getId(), today);
            int totalAvailable = batches.stream().mapToInt(PharmacyInventory::getStockQuantity).sum();
            if (totalAvailable < line.getQuantity()) {
                throw new ApiException(HttpStatus.CONFLICT, "ERR_OUT_OF_STOCK",
                        "Insufficient unexpired stock for " + med.getBrandName() + " (needed " + line.getQuantity() + ", available " + totalAvailable + ")");
            }

            int remainingToPick = line.getQuantity();
            for (PharmacyInventory batch : batches) {
                if (remainingToPick <= 0) break;
                int take = Math.min(remainingToPick, batch.getStockQuantity());
                batch.setStockQuantity(batch.getStockQuantity() - take);
                inventoryRepository.save(batch);
                remainingToPick -= take;

                BigDecimal batchCost = med.getUnitPrice().multiply(BigDecimal.valueOf(take));
                dispensedCharges.add(new ChargeItemInput(
                        "MEDICINE",
                        "Dispensed: " + med.getBrandName() + " (Batch " + batch.getBatchNumber() + ")",
                        take,
                        med.getUnitPrice()
                ));

                MedicineTransaction tx = new MedicineTransaction();
                tx.setTransactionCode("PTX-" + Year.now().getValue() + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase());
                tx.setInventory(batch);
                tx.setMedicine(med);
                tx.setPrescriptionId(rx.getId());
                tx.setPatientId(rx.getPatient().getId());
                tx.setTransactionType("DISPENSE");
                tx.setQuantityDelta(-take);
                tx.setUnitPrice(med.getUnitPrice());
                tx.setTotalAmount(batchCost);
                tx.setPerformedByUserId(actor.getId());
                tx.setNotes(req.notes() != null ? req.notes() : "Dispensed against " + rx.getPrescriptionCode());
                transactionRepository.save(tx);

                if (batch.getStockQuantity() <= batch.getReorderLevel()) {
                    notifyAdminsLowStock(batch, med);
                }
            }
        }

        rx.setStatus("DISPENSED");
        rx = prescriptionRepository.save(rx);

        // Avoid double-charging medicines already billed when DoctorService issued the prescription
        if (!billingService.hasPrescriptionCharges(rx.getPatient().getId(), rx.getPrescriptionCode())) {
            billingService.createInvoice(new CreateInvoiceRequest(
                    rx.getPatient().getId(), null, dispensedCharges,
                    "Pharmacy dispensing settlement for " + rx.getPrescriptionCode()
            ), actor, ipAddress);
        }

        notificationService.notifyUser(rx.getPatient().getUser(), "PHARMACY", "INFO",
                "Prescription Dispensed",
                "Medicines for " + rx.getPrescriptionCode() + " have been verified and dispensed.",
                "PRESCRIPTION", rx.getId());

        auditLogService.record(actor, "PRESCRIPTION_DISPENSED", "PRESCRIPTION", rx.getPrescriptionCode(),
                "Verified and dispensed prescription for patient=" + rx.getPatient().getPatientUid(), ipAddress);
        return rx;
    }

    private void notifyAdminsLowStock(PharmacyInventory batch, Medicine med) {
        userRepository.findAll().stream()
                .filter(u -> "ROLE_ADMIN".equals(u.getRole().getName()))
                .forEach(admin -> notificationService.notifyUser(admin, "PHARMACY", "WARNING",
                        "Low Stock Alert: " + med.getBrandName(),
                        "Batch " + batch.getBatchNumber() + " has " + batch.getStockQuantity() + " unit(s) remaining (reorder level " + batch.getReorderLevel() + ").",
                        "PHARMACY_INVENTORY", batch.getId()));
    }
}
