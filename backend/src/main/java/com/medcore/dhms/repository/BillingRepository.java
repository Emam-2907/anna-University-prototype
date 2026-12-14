package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Billing;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface BillingRepository extends JpaRepository<Billing, Long> {
    List<Billing> findByPatientIdOrderByIssuedAtDesc(Long patientId);
    Optional<Billing> findByInvoiceNumber(String invoiceNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Billing b WHERE b.id = :id")
    Optional<Billing> findByIdForUpdate(@Param("id") Long id);
}
