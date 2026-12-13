package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Admission;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AdmissionRepository extends JpaRepository<Admission, Long> {
    List<Admission> findAllByOrderByAdmittedAtDesc();
    List<Admission> findByPatientIdOrderByAdmittedAtDesc(Long patientId);
    Optional<Admission> findByPatientIdAndStatus(Long patientId, String status);
    long countByStatus(String status);
}
