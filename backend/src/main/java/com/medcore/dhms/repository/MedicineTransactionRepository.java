package com.medcore.dhms.repository;

import com.medcore.dhms.entity.MedicineTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MedicineTransactionRepository extends JpaRepository<MedicineTransaction, Long> {
    List<MedicineTransaction> findTop100ByOrderByCreatedAtDesc();
    List<MedicineTransaction> findByPatientIdOrderByCreatedAtDesc(Long patientId);
}
