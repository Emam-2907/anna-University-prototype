package com.medcore.dhms.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

@Service
public class SmtpEmailIntegrationService implements IntegrationProvider {

    private final String host;
    private final int port;
    private final String username;
    private final String password;

    public SmtpEmailIntegrationService(
            @Value("${dhms.integrations.smtp.host:}") String host,
            @Value("${dhms.integrations.smtp.port:587}") int port,
            @Value("${dhms.integrations.smtp.username:}") String username,
            @Value("${dhms.integrations.smtp.password:}") String password) {
        this.host = host == null ? "" : host.trim();
        this.port = port;
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password.trim();
    }

    @Override
    public IntegrationStatus getStatus() {
        List<String> missing = new ArrayList<>();
        if (host.isEmpty()) missing.add("DHMS_SMTP_HOST");
        if (username.isEmpty()) missing.add("DHMS_SMTP_USERNAME");
        if (password.isEmpty()) missing.add("DHMS_SMTP_PASSWORD");

        boolean configured = missing.isEmpty();
        return new IntegrationStatus(
                "smtp-email",
                "SMTP Clinical Notification Mailer",
                "MESSAGING",
                configured ? "CONFIGURED" : "NOT_CONFIGURED",
                configured,
                missing,
                configured
                        ? "SMTP relay configured for " + host + ":" + port
                        : "Set environment variables to enable outbound password reset and clinical alert emails."
        );
    }

    public boolean sendEmailIfConfigured(String to, String subject, String body) {
        if (!getStatus().configured()) {
            return false;
        }
        try {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(host);
            sender.setPort(port);
            sender.setUsername(username);
            sender.setPassword(password);
            Properties props = sender.getJavaMailProperties();
            props.put("mail.smtp.auth", "true");
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.connectiontimeout", "5000");
            props.put("mail.smtp.timeout", "5000");

            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(username);
            msg.setTo(to);
            msg.setSubject(subject);
            msg.setText(body);
            sender.send(msg);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }
}
