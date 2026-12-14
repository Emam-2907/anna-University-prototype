package com.medcore.dhms.controller;

import com.medcore.dhms.dto.Phase2Dtos.AssignNurseRequest;
import com.medcore.dhms.entity.NurseAssignment;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.security.SecurityUtils;
import com.medcore.dhms.service.AdminAnalyticsService;
import com.medcore.dhms.service.NotificationService;
import com.medcore.dhms.service.NurseService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
public class AdminController {

    private final AdminAnalyticsService analyticsService;
    private final NurseService nurseService;
    private final NotificationService notificationService;
    private final SecurityUtils securityUtils;

    public AdminController(
            AdminAnalyticsService analyticsService,
            NurseService nurseService,
            NotificationService notificationService,
            SecurityUtils securityUtils) {
        this.analyticsService = analyticsService;
        this.nurseService = nurseService;
        this.notificationService = notificationService;
        this.securityUtils = securityUtils;
    }

    @GetMapping("/analytics")
    public ResponseEntity<Map<String, Object>> analytics() {
        return ResponseEntity.ok(analyticsService.getHospitalAnalytics());
    }

    @PostMapping("/nurse-assignments")
    public ResponseEntity<NurseAssignment> assignNurse(
            @Valid @RequestBody AssignNurseRequest request,
            HttpServletRequest httpReq) {
        User actor = securityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(nurseService.assignNurseToPatient(request, actor, SecurityUtils.extractClientIp(httpReq)));
    }

    @GetMapping("/notifications")
    public ResponseEntity<?> notifications() {
        return ResponseEntity.ok(notificationService.getForUser(securityUtils.getCurrentUser().getId()));
    }
}
