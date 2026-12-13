package com.medcore.dhms.repository;

import com.medcore.dhms.entity.HospitalBed;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface HospitalBedRepository extends JpaRepository<HospitalBed, Long> {
    Optional<HospitalBed> findByBedCode(String bedCode);
    List<HospitalBed> findAllByOrderByWardTypeAscBedCodeAsc();
    List<HospitalBed> findByWardTypeAndStatusOrderByBedCodeAsc(String wardType, String status);
    long countByStatus(String status);
    long countByWardTypeAndStatus(String wardType, String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM HospitalBed b WHERE b.id = :id")
    Optional<HospitalBed> findByIdForUpdate(@Param("id") Long id);
}
