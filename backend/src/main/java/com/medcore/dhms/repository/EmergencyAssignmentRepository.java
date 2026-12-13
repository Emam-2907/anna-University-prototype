package com.medcore.dhms.repository;

import com.medcore.dhms.entity.EmergencyAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmergencyAssignmentRepository extends JpaRepository<EmergencyAssignment, Long> {
    List<EmergencyAssignment> findAllByOrderByAssignedAtDesc();
    Optional<EmergencyAssignment> findTopByEmergencyCaseIdOrderByAssignedAtDesc(Long emergencyCaseId);
}
