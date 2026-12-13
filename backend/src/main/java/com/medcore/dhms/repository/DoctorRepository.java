package com.medcore.dhms.repository;

import com.medcore.dhms.entity.Doctor;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DoctorRepository extends JpaRepository<Doctor, Long> {
    Optional<Doctor> findByUserId(Long userId);
    Optional<Doctor> findByDoctorCode(String doctorCode);
    boolean existsByLicenseNumber(String licenseNumber);
    List<Doctor> findByEmergencyDutyTrue();
    List<Doctor> findByAvailabilityStatusNot(String availabilityStatus);
}
