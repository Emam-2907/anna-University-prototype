package com.medcore.dhms.repository;

import com.medcore.dhms.entity.PatientConsent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface PatientConsentRepository extends JpaRepository<PatientConsent, Long> {
    List<PatientConsent> findByPatientId(Long patientId);
    List<PatientConsent> findByDoctorIdAndGrantedTrue(Long doctorId);
    Optional<PatientConsent> findByPatientIdAndDoctorIdAndScope(Long patientId, Long doctorId, String scope);
    boolean existsByPatientIdAndDoctorIdAndGrantedTrue(Long patientId, Long doctorId);
}
