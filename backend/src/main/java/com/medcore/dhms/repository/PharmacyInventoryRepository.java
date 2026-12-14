package com.medcore.dhms.repository;

import com.medcore.dhms.entity.PharmacyInventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PharmacyInventoryRepository extends JpaRepository<PharmacyInventory, Long> {
    List<PharmacyInventory> findAllByOrderByExpiryDateAsc();
    List<PharmacyInventory> findByMedicineIdOrderByExpiryDateAsc(Long medicineId);
    Optional<PharmacyInventory> findByBatchNumber(String batchNumber);
    List<PharmacyInventory> findByExpiryDateBefore(LocalDate cutoff);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PharmacyInventory p WHERE p.medicine.id = :medicineId AND p.expiryDate > :today AND p.stockQuantity > 0 ORDER BY p.expiryDate ASC")
    List<PharmacyInventory> findAvailableBatchesForUpdate(@Param("medicineId") Long medicineId, @Param("today") LocalDate today);
}
