package com.medcore.dhms.repository;

import com.medcore.dhms.entity.LabTest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface LabTestRepository extends JpaRepository<LabTest, Long> {
    List<LabTest> findByActiveTrueOrderByTestNameAsc();
    Optional<LabTest> findByTestCode(String testCode);
}
