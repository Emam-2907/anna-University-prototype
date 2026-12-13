package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PatientRepository extends JpaRepository<Patient, Long> {
    Optional<Patient> findByUserId(Long userId);
    Optional<Patient> findByPatientUid(String patientUid);
    List<Patient> findByAssignedDoctorIdOrderByCareStatusAsc(Long doctorId);
}
