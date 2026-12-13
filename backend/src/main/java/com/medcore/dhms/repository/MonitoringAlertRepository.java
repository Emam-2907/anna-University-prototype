package com.medcore.dhms.repository;

import com.medcore.dhms.entity.MonitoringAlert;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MonitoringAlertRepository extends JpaRepository<MonitoringAlert, Long> {
    List<MonitoringAlert> findByPatientIdOrderByCreatedAtDesc(Long patientId);
    List<MonitoringAlert> findByAcknowledgedFalseOrderByCreatedAtDesc();
    List<MonitoringAlert> findByNotifiedDoctorIdAndAcknowledgedFalseOrderByCreatedAtDesc(Long doctorId);
}
