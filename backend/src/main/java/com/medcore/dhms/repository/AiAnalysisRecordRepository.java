package com.medcore.dhms.repository;

import com.medcore.dhms.entity.AiAnalysisRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AiAnalysisRecordRepository extends JpaRepository<AiAnalysisRecord, Long> {
    List<AiAnalysisRecord> findByPatientIdOrderByCreatedAtDesc(Long patientId);
    List<AiAnalysisRecord> findByRequestedByDoctorIdOrderByCreatedAtDesc(Long doctorId);
}
