package com.medcore.dhms.repository;

import com.medcore.dhms.entity.LabReport;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LabReportRepository extends JpaRepository<LabReport, Long> {
    List<LabReport> findAllByOrderByRequestedAtDesc();
    List<LabReport> findByPatientIdOrderByRequestedAtDesc(Long patientId);
    List<LabReport> findByDoctorIdOrderByRequestedAtDesc(Long doctorId);
    long countByStatus(String status);
}
