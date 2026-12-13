-- ============================================================================
-- Digital Healthcare Management System (DHMS) - Phase 1
-- Normalized MySQL 8.0+ Database Schema
-- Mission: Improve Patient Safety, Eliminate Hospital Management Failures,
--          and Make Healthcare Transparent and Accessible.
-- ============================================================================

CREATE DATABASE IF NOT EXISTS dhms_phase1
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE dhms_phase1;

-- 1. ROLES
CREATE TABLE IF NOT EXISTS roles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(40) NOT NULL UNIQUE,
    description VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 2. USERS (Core authentication & identity)
CREATE TABLE IF NOT EXISTS users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_id BIGINT NOT NULL,
    email VARCHAR(150) NOT NULL UNIQUE,
    phone VARCHAR(20) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    preferred_language VARCHAR(10) NOT NULL DEFAULT 'en',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    locked_until TIMESTAMP NULL,
    last_login_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_users_role FOREIGN KEY (role_id) REFERENCES roles(id),
    CONSTRAINT chk_users_lang CHECK (preferred_language IN ('en','ta','hi','te','ml','kn'))
) ENGINE=InnoDB;

CREATE INDEX idx_users_role ON users(role_id);
CREATE INDEX idx_users_email ON users(email);

-- 3. USER SESSIONS (Stateful revocation & active session tracking)
CREATE TABLE IF NOT EXISTS user_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_jti VARCHAR(64) NOT NULL UNIQUE,
    ip_address VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    expires_at TIMESTAMP NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_sessions_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_sessions_user ON user_sessions(user_id);
CREATE INDEX idx_sessions_expires ON user_sessions(expires_at);

-- 4. PASSWORD RESET TOKENS
CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    expires_at TIMESTAMP NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_prt_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE INDEX idx_prt_user ON password_reset_tokens(user_id);

-- 5. DOCTORS
CREATE TABLE IF NOT EXISTS doctors (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    doctor_code VARCHAR(32) NOT NULL UNIQUE,
    specialization VARCHAR(120) NOT NULL,
    department VARCHAR(100) NOT NULL,
    license_number VARCHAR(64) NOT NULL UNIQUE,
    qualification VARCHAR(150) NOT NULL,
    consultation_fee DECIMAL(10,2) NOT NULL DEFAULT 500.00,
    availability_status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
    emergency_duty BOOLEAN NOT NULL DEFAULT FALSE,
    max_daily_patients INT NOT NULL DEFAULT 25,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_doctors_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_doctor_status CHECK (availability_status IN ('AVAILABLE','IN_CONSULTATION','ON_EMERGENCY','OFF_DUTY')),
    CONSTRAINT chk_doctor_fee CHECK (consultation_fee >= 0)
) ENGINE=InnoDB;

CREATE INDEX idx_doctors_dept ON doctors(department);
CREATE INDEX idx_doctors_emergency ON doctors(emergency_duty, availability_status);

-- 6. PATIENTS
CREATE TABLE IF NOT EXISTS patients (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    patient_uid VARCHAR(32) NOT NULL UNIQUE,
    date_of_birth DATE NOT NULL,
    gender VARCHAR(20) NOT NULL,
    blood_group VARCHAR(10) NOT NULL,
    address TEXT NOT NULL,
    emergency_contact_name VARCHAR(120) NOT NULL,
    emergency_contact_phone VARCHAR(20) NOT NULL,
    allergies TEXT NULL,
    chronic_conditions TEXT NULL,
    assigned_doctor_id BIGINT NULL,
    care_status VARCHAR(30) NOT NULL DEFAULT 'STABLE',
    privacy_consent_accepted BOOLEAN NOT NULL DEFAULT TRUE,
    consent_updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_patients_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_patients_doctor FOREIGN KEY (assigned_doctor_id) REFERENCES doctors(id) ON DELETE SET NULL,
    CONSTRAINT chk_patient_gender CHECK (gender IN ('MALE','FEMALE','OTHER')),
    CONSTRAINT chk_patient_blood CHECK (blood_group IN ('A+','A-','B+','B-','AB+','AB-','O+','O-','UNKNOWN')),
    CONSTRAINT chk_patient_care_status CHECK (care_status IN ('STABLE','OBSERVATION','CRITICAL','DISCHARGED'))
) ENGINE=InnoDB;

CREATE INDEX idx_patients_doctor ON patients(assigned_doctor_id);
CREATE INDEX idx_patients_status ON patients(care_status);

-- 7. PATIENT CONSENTS (Granular Indian Healthcare Data Privacy / DISHA / DPDP Consent)
CREATE TABLE IF NOT EXISTS patient_consents (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    scope VARCHAR(50) NOT NULL DEFAULT 'FULL_CLINICAL_HISTORY',
    granted BOOLEAN NOT NULL DEFAULT TRUE,
    granted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMP NULL,
    notes VARCHAR(255) NULL,
    CONSTRAINT fk_consent_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_consent_doctor FOREIGN KEY (doctor_id) REFERENCES doctors(id) ON DELETE CASCADE,
    CONSTRAINT uq_patient_doctor_scope UNIQUE (patient_id, doctor_id, scope)
) ENGINE=InnoDB;

-- 8. APPOINTMENTS
CREATE TABLE IF NOT EXISTS appointments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    appointment_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    scheduled_at TIMESTAMP NOT NULL,
    department VARCHAR(100) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
    priority_level VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    clinical_notes TEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_appt_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_appt_doctor FOREIGN KEY (doctor_id) REFERENCES doctors(id) ON DELETE CASCADE,
    CONSTRAINT chk_appt_status CHECK (status IN ('SCHEDULED','CHECKED_IN','IN_PROGRESS','COMPLETED','CANCELLED')),
    CONSTRAINT chk_appt_priority CHECK (priority_level IN ('NORMAL','FOLLOW_UP','URGENT'))
) ENGINE=InnoDB;

CREATE INDEX idx_appt_patient_time ON appointments(patient_id, scheduled_at);
CREATE INDEX idx_appt_doctor_time ON appointments(doctor_id, scheduled_at);

-- 9. MEDICAL RECORDS (Consultations & Treatment Progress)
CREATE TABLE IF NOT EXISTS medical_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    record_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    appointment_id BIGINT NULL,
    visit_date TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    chief_complaint VARCHAR(300) NOT NULL,
    diagnosis VARCHAR(500) NOT NULL,
    treatment_plan TEXT NOT NULL,
    treatment_progress VARCHAR(40) NOT NULL DEFAULT 'ACTIVE',
    vitals_summary VARCHAR(255) NULL,
    clinical_attention_required BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_mr_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_mr_doctor FOREIGN KEY (doctor_id) REFERENCES doctors(id),
    CONSTRAINT fk_mr_appt FOREIGN KEY (appointment_id) REFERENCES appointments(id) ON DELETE SET NULL,
    CONSTRAINT chk_mr_progress CHECK (treatment_progress IN ('ACTIVE','IMPROVING','MONITORING','CRITICAL','COMPLETED'))
) ENGINE=InnoDB;

CREATE INDEX idx_mr_patient ON medical_records(patient_id, visit_date);
CREATE INDEX idx_mr_doctor ON medical_records(doctor_id);

-- 10. MEDICINES (Master Pharmacy Catalog)
CREATE TABLE IF NOT EXISTS medicines (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    medicine_code VARCHAR(32) NOT NULL UNIQUE,
    generic_name VARCHAR(150) NOT NULL,
    brand_name VARCHAR(150) NOT NULL,
    dosage_form VARCHAR(60) NOT NULL,
    strength VARCHAR(60) NOT NULL,
    unit_price DECIMAL(10,2) NOT NULL,
    safety_warnings TEXT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT chk_med_price CHECK (unit_price >= 0)
) ENGINE=InnoDB;

-- 11. PRESCRIPTIONS
CREATE TABLE IF NOT EXISTS prescriptions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    prescription_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    medical_record_id BIGINT NULL,
    prescribed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    instructions TEXT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_rx_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_rx_doctor FOREIGN KEY (doctor_id) REFERENCES doctors(id),
    CONSTRAINT fk_rx_mr FOREIGN KEY (medical_record_id) REFERENCES medical_records(id) ON DELETE SET NULL,
    CONSTRAINT chk_rx_status CHECK (status IN ('ACTIVE','DISPENSED','COMPLETED','CANCELLED'))
) ENGINE=InnoDB;

CREATE INDEX idx_rx_patient ON prescriptions(patient_id);

-- 11b. PRESCRIPTION ITEMS (Normalized medicine lines per prescription)
CREATE TABLE IF NOT EXISTS prescription_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    prescription_id BIGINT NOT NULL,
    medicine_id BIGINT NOT NULL,
    dosage VARCHAR(80) NOT NULL,
    frequency VARCHAR(80) NOT NULL,
    duration_days INT NOT NULL,
    quantity INT NOT NULL,
    notes VARCHAR(255) NULL,
    CONSTRAINT fk_rxi_rx FOREIGN KEY (prescription_id) REFERENCES prescriptions(id) ON DELETE CASCADE,
    CONSTRAINT fk_rxi_med FOREIGN KEY (medicine_id) REFERENCES medicines(id),
    CONSTRAINT chk_rxi_days CHECK (duration_days > 0),
    CONSTRAINT chk_rxi_qty CHECK (quantity > 0)
) ENGINE=InnoDB;

-- 12. MEDICAL REPORTS (Lab Tests, Radiology & Diagnostic Recommendations)
CREATE TABLE IF NOT EXISTS medical_reports (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    report_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    medical_record_id BIGINT NULL,
    test_name VARCHAR(180) NOT NULL,
    test_category VARCHAR(80) NOT NULL,
    recommendation_notes VARCHAR(500) NULL,
    result_summary TEXT NULL,
    abnormality_flag VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    status VARCHAR(30) NOT NULL DEFAULT 'RECOMMENDED',
    recommended_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP NULL,
    CONSTRAINT fk_rep_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_rep_doctor FOREIGN KEY (doctor_id) REFERENCES doctors(id),
    CONSTRAINT fk_rep_mr FOREIGN KEY (medical_record_id) REFERENCES medical_records(id) ON DELETE SET NULL,
    CONSTRAINT chk_rep_flag CHECK (abnormality_flag IN ('PENDING','NORMAL','ABNORMAL','CRITICAL')),
    CONSTRAINT chk_rep_status CHECK (status IN ('RECOMMENDED','SAMPLE_COLLECTED','IN_LAB','COMPLETED'))
) ENGINE=InnoDB;

CREATE INDEX idx_rep_patient ON medical_reports(patient_id);

-- 13. BILLING (Centralized Transparent Hospital Billing)
CREATE TABLE IF NOT EXISTS billing (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    invoice_number VARCHAR(40) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    appointment_id BIGINT NULL,
    consultation_fee DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    test_charges DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    medicine_charges DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    room_charges DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    other_charges DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    total_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    remaining_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    status VARCHAR(30) NOT NULL DEFAULT 'UNPAID',
    charge_notes VARCHAR(500) NULL,
    issued_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_bill_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_bill_appt FOREIGN KEY (appointment_id) REFERENCES appointments(id) ON DELETE SET NULL,
    CONSTRAINT chk_bill_amounts CHECK (
        consultation_fee >= 0 AND test_charges >= 0 AND medicine_charges >= 0
        AND room_charges >= 0 AND other_charges >= 0
        AND total_amount >= 0 AND paid_amount >= 0 AND remaining_amount >= 0
    ),
    CONSTRAINT chk_bill_status CHECK (status IN ('UNPAID','PARTIALLY_PAID','PAID','WAIVED'))
) ENGINE=InnoDB;

CREATE INDEX idx_bill_patient ON billing(patient_id, issued_at);

-- 13b. BILLING LINE ITEMS (Itemized auditability for every rupee charged)
CREATE TABLE IF NOT EXISTS billing_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    billing_id BIGINT NOT NULL,
    category VARCHAR(40) NOT NULL,
    description VARCHAR(255) NOT NULL,
    quantity INT NOT NULL DEFAULT 1,
    unit_amount DECIMAL(12,2) NOT NULL,
    line_total DECIMAL(12,2) NOT NULL,
    authorized_by_user_id BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_bi_billing FOREIGN KEY (billing_id) REFERENCES billing(id) ON DELETE CASCADE,
    CONSTRAINT fk_bi_auth_user FOREIGN KEY (authorized_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_bi_category CHECK (category IN ('CONSULTATION','TEST','MEDICINE','ROOM','OTHER'))
) ENGINE=InnoDB;

-- 14. PAYMENTS
CREATE TABLE IF NOT EXISTS payments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    receipt_number VARCHAR(40) NOT NULL UNIQUE,
    billing_id BIGINT NOT NULL,
    patient_id BIGINT NOT NULL,
    amount DECIMAL(12,2) NOT NULL,
    payment_method VARCHAR(30) NOT NULL,
    transaction_reference VARCHAR(100) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
    paid_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    notes VARCHAR(255) NULL,
    CONSTRAINT fk_pay_billing FOREIGN KEY (billing_id) REFERENCES billing(id) ON DELETE CASCADE,
    CONSTRAINT fk_pay_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT chk_pay_amount CHECK (amount > 0),
    CONSTRAINT chk_pay_method CHECK (payment_method IN ('UPI','CARD','NET_BANKING','CASH','INSURANCE')),
    CONSTRAINT chk_pay_status CHECK (status IN ('SUCCESS','PENDING','FAILED','REFUNDED'))
) ENGINE=InnoDB;

CREATE INDEX idx_pay_billing ON payments(billing_id);
CREATE INDEX idx_pay_patient ON payments(patient_id);

-- 15. EMERGENCY CASES
CREATE TABLE IF NOT EXISTS emergency_cases (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NULL,
    patient_name VARCHAR(120) NOT NULL,
    contact_phone VARCHAR(20) NOT NULL,
    age INT NOT NULL,
    blood_group VARCHAR(10) NOT NULL DEFAULT 'UNKNOWN',
    symptoms TEXT NOT NULL,
    heart_rate INT NULL,
    systolic_bp INT NULL,
    spo2 INT NULL,
    temperature_c DECIMAL(4,1) NULL,
    consciousness_level VARCHAR(20) NOT NULL DEFAULT 'ALERT',
    priority_score INT NOT NULL,
    severity_level VARCHAR(20) NOT NULL,
    priority_engine_source VARCHAR(40) NOT NULL DEFAULT 'CPP_TRIAGE_ENGINE',
    clinician_override_severity VARCHAR(20) NULL,
    assigned_doctor_id BIGINT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REGISTERED',
    registered_by_user_id BIGINT NOT NULL,
    registered_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_em_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE SET NULL,
    CONSTRAINT fk_em_doctor FOREIGN KEY (assigned_doctor_id) REFERENCES doctors(id) ON DELETE SET NULL,
    CONSTRAINT fk_em_user FOREIGN KEY (registered_by_user_id) REFERENCES users(id),
    CONSTRAINT chk_em_severity CHECK (severity_level IN ('CRITICAL','HIGH','MODERATE','LOW')),
    CONSTRAINT chk_em_status CHECK (status IN ('REGISTERED','TRIAGED','IN_TREATMENT','STABILIZED','TRANSFERRED','DISCHARGED'))
) ENGINE=InnoDB;

CREATE INDEX idx_em_priority ON emergency_cases(status, priority_score DESC);
CREATE INDEX idx_em_doctor ON emergency_cases(assigned_doctor_id);

-- 16. NOTIFICATIONS
CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    category VARCHAR(40) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    title VARCHAR(180) NOT NULL,
    message TEXT NOT NULL,
    reference_type VARCHAR(40) NULL,
    reference_id BIGINT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_notif_severity CHECK (severity IN ('INFO','WARNING','CRITICAL'))
) ENGINE=InnoDB;

CREATE INDEX idx_notif_user_read ON notifications(user_id, is_read, created_at DESC);

-- 17. AUDIT LOGS (Immutable Security & Billing Accountability Trail)
CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_user_id BIGINT NULL,
    actor_role VARCHAR(40) NOT NULL,
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(60) NOT NULL,
    entity_id VARCHAR(64) NULL,
    details TEXT NOT NULL,
    ip_address VARCHAR(64) NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_user FOREIGN KEY (actor_user_id) REFERENCES users(id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE INDEX idx_audit_entity ON audit_logs(entity_type, entity_id);
CREATE INDEX idx_audit_actor ON audit_logs(actor_user_id, created_at DESC);
