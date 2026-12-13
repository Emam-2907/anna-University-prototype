package com.medcore.dhms.repository;

import com.medcore.dhms.entity.MedicationAdministration;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MedicationAdministrationRepository extends JpaRepository<MedicationAdministration, Long> {
    List<MedicationAdministration> findByPatientIdOrderByAdministeredAtDesc(Long patientId);
    List<MedicationAdministration> findByNurseIdOrderByAdministeredAtDesc(Long nurseId);
}
