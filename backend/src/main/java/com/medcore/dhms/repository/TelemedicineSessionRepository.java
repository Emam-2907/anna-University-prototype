package com.medcore.dhms.repository;

import com.medcore.dhms.entity.TelemedicineSession;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TelemedicineSessionRepository extends JpaRepository<TelemedicineSession, Long> {
    List<TelemedicineSession> findByPatientIdOrderByScheduledAtDesc(Long patientId);
    List<TelemedicineSession> findByDoctorIdOrderByScheduledAtDesc(Long doctorId);
    List<TelemedicineSession> findAllByOrderByScheduledAtDesc();
}
