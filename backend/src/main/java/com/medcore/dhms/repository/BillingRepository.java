package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Billing;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BillingRepository extends JpaRepository<Billing, Long> {
    List<Billing> findByPatientIdOrderByIssuedAtDesc(Long patientId);
    Optional<Billing> findByInvoiceNumber(String invoiceNumber);
}
