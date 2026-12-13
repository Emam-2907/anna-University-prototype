package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByPatientIdOrderByPaidAtDesc(Long patientId);
    List<Payment> findByBillingIdOrderByPaidAtDesc(Long billingId);
}
