package com.medcore.dhms.security;

import com.medcore.dhms.entity.Doctor;
import com.medcore.dhms.entity.Nurse;
import com.medcore.dhms.entity.Patient;
import com.medcore.dhms.entity.User;
import com.medcore.dhms.exception.ApiException;
import com.medcore.dhms.repository.DoctorRepository;
import com.medcore.dhms.repository.NurseRepository;
import com.medcore.dhms.repository.PatientRepository;
import com.medcore.dhms.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class SecurityUtils {

    private final UserRepository userRepository;
    private final PatientRepository patientRepository;
    private final DoctorRepository doctorRepository;
    private final NurseRepository nurseRepository;

    public SecurityUtils(
            UserRepository userRepository,
            PatientRepository patientRepository,
            DoctorRepository doctorRepository,
            NurseRepository nurseRepository) {
        this.userRepository = userRepository;
        this.patientRepository = patientRepository;
        this.doctorRepository = doctorRepository;
        this.nurseRepository = nurseRepository;
    }

    public User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "ERR_UNAUTHORIZED", "Authentication required");
        }
        return userRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "ERR_UNAUTHORIZED", "User session invalid"));
    }

    public String getCurrentTokenJti() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getCredentials() instanceof String jti) {
            return jti;
        }
        return null;
    }

    public Patient getCurrentPatient() {
        User user = getCurrentUser();
        return patientRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Patient profile required"));
    }

    public Doctor getCurrentDoctor() {
        User user = getCurrentUser();
        return doctorRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Doctor profile required"));
    }

    public Nurse getCurrentNurse() {
        User user = getCurrentUser();
        return nurseRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, "ERR_ACCESS_DENIED", "Nurse profile required"));
    }

    public static String extractClientIp(HttpServletRequest request) {
        if (request == null) return "unknown";
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
