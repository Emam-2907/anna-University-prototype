package com.medcore.dhms.security;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;

    public SecurityConfig(JwtAuthFilter jwtAuthFilter) {
        this.jwtAuthFilter = jwtAuthFilter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .headers(headers -> headers
                .frameOptions(frame -> frame.sameOrigin())
                .contentSecurityPolicy(csp -> csp.policyDirectives(
                    "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; media-src 'self' blob:; font-src 'self'; connect-src 'self'"))
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, authEx) -> {
                    res.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"errorCode\":\"ERR_UNAUTHORIZED\",\"message\":\"Authentication required\"}");
                })
                .accessDeniedHandler((req, res, deniedEx) -> {
                    res.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    res.setContentType("application/json");
                    res.getWriter().write("{\"errorCode\":\"ERR_ACCESS_DENIED\",\"message\":\"Insufficient role permissions\"}");
                })
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(
                    "/", "/index.html", "/patient-dashboard.html", "/doctor-dashboard.html",
                    "/emergency.html", "/nurse-dashboard.html", "/admin-dashboard.html", "/telemedicine.html",
                    "/css/**", "/js/**", "/favicon.ico",
                    "/api/auth/register/patient", "/api/auth/register/doctor", "/api/auth/register/nurse",
                    "/api/auth/login", "/api/auth/forgot-password", "/api/auth/reset-password",
                    "/api/public/**", "/api/health", "/api/monitoring/device-ingest"
                ).permitAll()
                .requestMatchers("/api/auth/register/admin").hasAuthority("ROLE_ADMIN")
                .requestMatchers("/api/patient/**").hasAuthority("ROLE_PATIENT")
                .requestMatchers("/api/doctor/**").hasAuthority("ROLE_DOCTOR")
                .requestMatchers("/api/nurse/**").hasAuthority("ROLE_NURSE")
                .requestMatchers("/api/admin/**").hasAuthority("ROLE_ADMIN")
                .requestMatchers("/api/emergency/**").hasAnyAuthority("ROLE_DOCTOR", "ROLE_NURSE", "ROLE_ADMIN")
                .requestMatchers("/api/billing/patient/**").hasAuthority("ROLE_PATIENT")
                .requestMatchers("/api/billing/hospital/**").hasAnyAuthority("ROLE_DOCTOR", "ROLE_ADMIN")
                .requestMatchers("/api/beds/**").hasAnyAuthority("ROLE_DOCTOR", "ROLE_NURSE", "ROLE_ADMIN")
                .requestMatchers("/api/lab/patient/**").hasAuthority("ROLE_PATIENT")
                .requestMatchers("/api/lab/**").hasAnyAuthority("ROLE_PATIENT", "ROLE_DOCTOR", "ROLE_NURSE", "ROLE_ADMIN")
                .requestMatchers("/api/pharmacy/**").hasAnyAuthority("ROLE_DOCTOR", "ROLE_NURSE", "ROLE_ADMIN")
                .requestMatchers("/api/ai/**").hasAuthority("ROLE_DOCTOR")
                .requestMatchers("/api/monitoring/**").hasAnyAuthority("ROLE_PATIENT", "ROLE_DOCTOR", "ROLE_NURSE", "ROLE_ADMIN")
                .requestMatchers("/api/telemedicine/**").hasAnyAuthority("ROLE_PATIENT", "ROLE_DOCTOR")
                .requestMatchers("/api/integrations/**").hasAnyAuthority("ROLE_DOCTOR", "ROLE_ADMIN")
                .anyRequest().authenticated()
            )
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }
}
