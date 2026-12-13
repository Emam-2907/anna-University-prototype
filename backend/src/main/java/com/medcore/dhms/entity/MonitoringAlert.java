package com.medcore.dhms.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "monitoring_alerts")
public class MonitoringAlert {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "patient_id", nullable = false)
    private Patient patient;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reading_id", nullable = false)
    private HealthReading reading;

    @Column(nullable = false, length = 20)
    private String severity;

    @Column(name = "parameter_name", nullable = false, length = 60)
    private String parameterName;

    @Column(name = "observed_value", nullable = false, length = 60)
    private String observedValue;

    @Column(name = "threshold_rule", nullable = false, length = 120)
    private String thresholdRule;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(name = "notified_doctor_id")
    private Long notifiedDoctorId;

    @Column(nullable = false)
    private boolean acknowledged = false;

    @Column(name = "acknowledged_by_user_id")
    private Long acknowledgedByUserId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    public Long getId() { return id; }
    public Patient getPatient() { return patient; }
    public void setPatient(Patient patient) { this.patient = patient; }
    public HealthReading getReading() { return reading; }
    public void setReading(HealthReading reading) { this.reading = reading; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getParameterName() { return parameterName; }
    public void setParameterName(String parameterName) { this.parameterName = parameterName; }
    public String getObservedValue() { return observedValue; }
    public void setObservedValue(String observedValue) { this.observedValue = observedValue; }
    public String getThresholdRule() { return thresholdRule; }
    public void setThresholdRule(String thresholdRule) { this.thresholdRule = thresholdRule; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public Long getNotifiedDoctorId() { return notifiedDoctorId; }
    public void setNotifiedDoctorId(Long notifiedDoctorId) { this.notifiedDoctorId = notifiedDoctorId; }
    public boolean isAcknowledged() { return acknowledged; }
    public void setAcknowledged(boolean acknowledged) { this.acknowledged = acknowledged; }
    public Long getAcknowledgedByUserId() { return acknowledgedByUserId; }
    public void setAcknowledgedByUserId(Long acknowledgedByUserId) { this.acknowledgedByUserId = acknowledgedByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getAcknowledgedAt() { return acknowledgedAt; }
    public void setAcknowledgedAt(Instant acknowledgedAt) { this.acknowledgedAt = acknowledgedAt; }
}
