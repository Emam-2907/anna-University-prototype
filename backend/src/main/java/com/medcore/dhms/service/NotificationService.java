package com.medcore.dhms.service;

import com.medcore.dhms.dto.PatientDtos.NotificationView;
import com.medcore.dhms.entity.Notification;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.integration.SmsWebhookIntegrationService;
import com.medcore.dhms.integration.SmtpEmailIntegrationService;
import com.medcore.dhms.repository.NotificationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final SmtpEmailIntegrationService smtpService;
    private final SmsWebhookIntegrationService smsService;

    public NotificationService(
            NotificationRepository notificationRepository,
            SmtpEmailIntegrationService smtpService,
            SmsWebhookIntegrationService smsService) {
        this.notificationRepository = notificationRepository;
        this.smtpService = smtpService;
        this.smsService = smsService;
    }

    @Transactional
    public void notifyUser(User user, String category, String severity, String title, String message, String refType, Long refId) {
        if (user == null) return;
        Notification n = new Notification();
        n.setUser(user);
        n.setCategory(category);
        n.setSeverity(severity);
        n.setTitle(title);
        n.setMessage(message);
        n.setReferenceType(refType);
        n.setReferenceId(refId);
        n.setDeliveryChannel("IN_APP");
        n.setDeliveryStatus("DELIVERED");
        notificationRepository.save(n);

        // Attempt optional outbound channels with explicit status tracking
        if ("CRITICAL".equals(severity) && smsService.getStatus().configured()) {
            Notification sms = new Notification();
            sms.setUser(user);
            sms.setCategory(category);
            sms.setSeverity(severity);
            sms.setTitle(title);
            sms.setMessage(message);
            sms.setReferenceType(refType);
            sms.setReferenceId(refId);
            sms.setDeliveryChannel("SMS");
            boolean ok = smsService.dispatchEmergencyAlert(user.getPhone(), title + ": " + message);
            sms.setDeliveryStatus(ok ? "DELIVERED" : "FAILED");
            sms.setDeliveryError(ok ? null : "SMS webhook dispatch returned non-2xx or network error");
            notificationRepository.save(sms);
        }

        if (("CRITICAL".equals(severity) || "WARNING".equals(severity)) && smtpService.getStatus().configured()) {
            Notification emailNotif = new Notification();
            emailNotif.setUser(user);
            emailNotif.setCategory(category);
            emailNotif.setSeverity(severity);
            emailNotif.setTitle(title);
            emailNotif.setMessage(message);
            emailNotif.setReferenceType(refType);
            emailNotif.setReferenceId(refId);
            emailNotif.setDeliveryChannel("EMAIL");
            boolean ok = smtpService.sendEmailIfConfigured(user.getEmail(), "[MedCore] " + title, message);
            emailNotif.setDeliveryStatus(ok ? "DELIVERED" : "FAILED");
            emailNotif.setDeliveryError(ok ? null : "SMTP dispatch failed");
            notificationRepository.save(emailNotif);
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationView> getForUser(Long userId) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(n -> new NotificationView(
                        n.getId(),
                        n.getCategory(),
                        n.getSeverity(),
                        n.getTitle(),
                        n.getMessage(),
                        n.isRead(),
                        n.getCreatedAt(),
                        n.getDeliveryChannel(),
                        n.getDeliveryStatus(),
                        n.getDeliveryError()
                ))
                .toList();
    }

    @Transactional
    public void markRead(Long notificationId, Long userId) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "ERR_NOT_FOUND", "Notification not found"));
        if (!n.getUser().getId().equals(userId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Cannot modify another user's notification");
        }
        n.setRead(true);
        notificationRepository.save(n);
    }
}
