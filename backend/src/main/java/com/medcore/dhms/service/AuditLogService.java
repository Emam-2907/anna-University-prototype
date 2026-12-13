package com.medcore.dhms.service;

import com.medcore.dhms.entity.AuditLog;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.repository.AuditLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(User actor, String action, String entityType, String entityId, String details, String ipAddress) {
        AuditLog log = new AuditLog();
        if (actor != null) {
            log.setActorUserId(actor.getId());
            log.setActorRole(actor.getRole().getName());
        } else {
            log.setActorRole("ANONYMOUS");
        }
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details);
        log.setIpAddress(ipAddress);
        log.setStatus("SUCCESS");
        auditLogRepository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long actorUserId, String role, String action, String entityType, String entityId, String details, String ipAddress) {
        AuditLog log = new AuditLog();
        log.setActorUserId(actorUserId);
        log.setActorRole(role != null ? role : "ANONYMOUS");
        log.setAction(action);
        log.setEntityType(entityType);
        log.setEntityId(entityId);
        log.setDetails(details);
        log.setIpAddress(ipAddress);
        log.setStatus("FAILURE");
        auditLogRepository.save(log);
    }
}
