package com.medcore.dhms.repository;

import com.medcore.dhms.entity.HealthReading;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface HealthReadingRepository extends JpaRepository<HealthReading, Long> {
    List<HealthReading> findByPatientIdOrderByRecordedAtDesc(Long patientId);
    List<HealthReading> findTop20ByPatientIdOrderByRecordedAtDesc(Long patientId);
}
