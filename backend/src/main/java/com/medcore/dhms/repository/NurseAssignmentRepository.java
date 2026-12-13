package com.medcore.dhms.repository;

import com.medcore.dhms.entity.NurseAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface NurseAssignmentRepository extends JpaRepository<NurseAssignment, Long> {
    List<NurseAssignment> findByNurseIdAndActiveTrueOrderByAssignedAtDesc(Long nurseId);
    List<NurseAssignment> findByPatientIdAndActiveTrue(Long patientId);
    boolean existsByNurseIdAndPatientIdAndActiveTrue(Long nurseId, Long patientId);
}
