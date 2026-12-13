package com.medcore.dhms.repository;

import com.medcore.dhms.entity.LoginSecurityEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LoginSecurityEventRepository extends JpaRepository<LoginSecurityEvent, Long> {
    List<LoginSecurityEvent> findTop50ByOrderByCreatedAtDesc();
    List<LoginSecurityEvent> findByUserIdOrderByCreatedAtDesc(Long userId);
}
