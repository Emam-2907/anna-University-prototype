package com.medcore.dhms.repository;

import com.medcore.dhms.entity.PharmacyInventory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PharmacyInventoryRepository extends JpaRepository<PharmacyInventory, Long> {
    List<PharmacyInventory> findAllByOrderByExpiryDateAsc();
    List<PharmacyInventory> findByMedicineIdOrderByExpiryDateAsc(Long medicineId);
    Optional<PharmacyInventory> findByBatchNumber(String batchNumber);
    List<PharmacyInventory> findByExpiryDateBefore(LocalDate cutoff);
}
