package com.medcore.dhms.repository;

import com.medcore.dhms.entity.MedicalReport;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MedicalReportRepository extends JpaRepository<MedicalReport, Long> {
    List<MedicalReport> findByPatientIdOrderByRecommendedAtDesc(Long patientId);
    List<MedicalReport> findByDoctorIdOrderByRecommendedAtDesc(Long doctorId);
}
