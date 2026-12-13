package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Discharge;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface DischargeRepository extends JpaRepository<Discharge, Long> {
    List<Discharge> findAllByOrderByDischargedAtDesc();
    List<Discharge> findByPatientIdOrderByDischargedAtDesc(Long patientId);
}
