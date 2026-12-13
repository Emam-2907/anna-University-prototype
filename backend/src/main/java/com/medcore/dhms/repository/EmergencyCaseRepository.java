package com.medcore.dhms.repository;

import com.medcore.dhms.entity.EmergencyCase;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface EmergencyCaseRepository extends JpaRepository<EmergencyCase, Long> {
    List<EmergencyCase> findAllByOrderByPriorityScoreDescRegisteredAtDesc();
    List<EmergencyCase> findByAssignedDoctorIdOrderByPriorityScoreDesc(Long doctorId);
    long countByAssignedDoctorIdAndStatusIn(Long doctorId, List<String> statuses);
}
