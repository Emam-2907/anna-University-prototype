package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Medicine;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MedicineRepository extends JpaRepository<Medicine, Long> {
    List<Medicine> findByActiveTrueOrderByGenericNameAsc();
    Optional<Medicine> findByMedicineCode(String medicineCode);
}
