-- ============================================================================
-- Digital Healthcare Management System (DHMS) - Phase 2 Database Extensions
-- Extends Phase 1 schema (dhms_phase1) cleanly without breaking existing tables.
-- ============================================================================

USE dhms_phase1;

-- 1 & 2. Idempotent MySQL 8.0+ column helper for Phase 2 extensions
DROP PROCEDURE IF EXISTS dhms_add_col_if_missing;
DELIMITER $$
CREATE PROCEDURE dhms_add_col_if_missing(
    IN tbl_name VARCHAR(64),
    IN col_name VARCHAR(64),
    IN col_def VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = tbl_name
          AND COLUMN_NAME = col_name
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE ', tbl_name, ' ADD COLUMN ', col_name, ' ', col_def);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

CALL dhms_add_col_if_missing('users', 'mfa_enabled', 'BOOLEAN NOT NULL DEFAULT FALSE');
CALL dhms_add_col_if_missing('users', 'mfa_secret', 'VARCHAR(64) NULL');
CALL dhms_add_col_if_missing('users', 'last_login_ip', 'VARCHAR(64) NULL');
CALL dhms_add_col_if_missing('users', 'last_user_agent', 'VARCHAR(255) NULL');

CALL dhms_add_col_if_missing('notifications', 'delivery_channel', "VARCHAR(20) NOT NULL DEFAULT 'IN_APP'");
CALL dhms_add_col_if_missing('notifications', 'delivery_status', "VARCHAR(30) NOT NULL DEFAULT 'DELIVERED'");
CALL dhms_add_col_if_missing('notifications', 'delivery_error', 'VARCHAR(255) NULL');

DROP PROCEDURE IF EXISTS dhms_add_col_if_missing;

-- 3. Suspicious Login & Security Events
CREATE TABLE IF NOT EXISTS login_security_events (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NULL,
    email VARCHAR(150) NOT NULL,
    event_type VARCHAR(50) NOT NULL,
    ip_address VARCHAR(64) NULL,
    user_agent VARCHAR(255) NULL,
    risk_level VARCHAR(20) NOT NULL DEFAULT 'LOW',
    details VARCHAR(500) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_lse_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_lse_risk CHECK (risk_level IN ('LOW','MEDIUM','HIGH','CRITICAL')),
    INDEX idx_lse_user (user_id, created_at DESC)
) ENGINE=InnoDB;

-- 4. Smart Patient Health Monitoring
CREATE TABLE IF NOT EXISTS health_readings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    recorded_by_user_id BIGINT NULL,
    source_type VARCHAR(30) NOT NULL DEFAULT 'MANUAL_CLINICAL',
    device_identifier VARCHAR(80) NULL,
    heart_rate INT NOT NULL,
    systolic_bp INT NOT NULL,
    diastolic_bp INT NOT NULL,
    spo2 INT NOT NULL,
    temperature_c DECIMAL(4,1) NOT NULL,
    respiratory_rate INT NULL,
    notes VARCHAR(500) NULL,
    is_critical BOOLEAN NOT NULL DEFAULT FALSE,
    recorded_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_hr_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_hr_user FOREIGN KEY (recorded_by_user_id) REFERENCES users(id) ON DELETE SET NULL,
    CONSTRAINT chk_hr_source CHECK (source_type IN ('MANUAL_CLINICAL','WEARABLE_DEVICE','PATIENT_SELF')),
    INDEX idx_hr_patient_time (patient_id, recorded_at DESC)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS monitoring_alerts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    reading_id BIGINT NOT NULL,
    severity VARCHAR(20) NOT NULL,
    parameter_name VARCHAR(60) NOT NULL,
    observed_value VARCHAR(60) NOT NULL,
    threshold_rule VARCHAR(120) NOT NULL,
    message VARCHAR(500) NOT NULL,
    notified_doctor_id BIGINT NULL,
    acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    acknowledged_by_user_id BIGINT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    acknowledged_at TIMESTAMP NULL,
    CONSTRAINT fk_ma_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_ma_reading FOREIGN KEY (reading_id) REFERENCES health_readings(id) ON DELETE CASCADE,
    CONSTRAINT fk_ma_doctor FOREIGN KEY (notified_doctor_id) REFERENCES doctors(id) ON DELETE SET NULL,
    CONSTRAINT chk_ma_sev CHECK (severity IN ('WARNING','CRITICAL')),
    INDEX idx_ma_patient (patient_id, acknowledged, created_at DESC)
) ENGINE=InnoDB;

-- 5. AI-Assisted Clinical Support Records (Advisory only; Doctor Approval Required)
CREATE TABLE IF NOT EXISTS ai_analysis_records (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    patient_id BIGINT NOT NULL,
    requested_by_doctor_id BIGINT NOT NULL,
    analysis_type VARCHAR(40) NOT NULL,
    input_summary TEXT NOT NULL,
    ai_suggestion TEXT NOT NULL,
    risk_level VARCHAR(20) NOT NULL DEFAULT 'LOW',
    engine_source VARCHAR(40) NOT NULL,
    advisory_only BOOLEAN NOT NULL DEFAULT TRUE,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_DOCTOR_REVIEW',
    reviewed_by_doctor_id BIGINT NULL,
    doctor_notes VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP NULL,
    CONSTRAINT fk_ai_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_ai_req_doc FOREIGN KEY (requested_by_doctor_id) REFERENCES doctors(id),
    CONSTRAINT fk_ai_rev_doc FOREIGN KEY (reviewed_by_doctor_id) REFERENCES doctors(id),
    CONSTRAINT chk_ai_type CHECK (analysis_type IN ('REPORT_SUMMARY','HISTORY_SUMMARY','MEDICATION_CONFLICT','RISK_ANALYSIS','TREND_ANALYSIS')),
    CONSTRAINT chk_ai_status CHECK (approval_status IN ('PENDING_DOCTOR_REVIEW','APPROVED_BY_DOCTOR','DISMISSED')),
    INDEX idx_ai_patient (patient_id, created_at DESC)
) ENGINE=InnoDB;

-- 6. Hospital Bed Management, Admissions & Discharges
CREATE TABLE IF NOT EXISTS hospital_beds (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bed_code VARCHAR(32) NOT NULL UNIQUE,
    ward_type VARCHAR(30) NOT NULL,
    ward_name VARCHAR(100) NOT NULL,
    floor_number VARCHAR(20) NOT NULL,
    daily_rate DECIMAL(10,2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
    current_patient_id BIGINT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_bed_patient FOREIGN KEY (current_patient_id) REFERENCES patients(id) ON DELETE SET NULL,
    CONSTRAINT chk_bed_ward CHECK (ward_type IN ('ICU','EMERGENCY','GENERAL_WARD')),
    CONSTRAINT chk_bed_status CHECK (status IN ('AVAILABLE','OCCUPIED','MAINTENANCE','RESERVED')),
    INDEX idx_bed_ward_status (ward_type, status)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS admissions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    admission_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    admitting_doctor_id BIGINT NOT NULL,
    bed_id BIGINT NOT NULL,
    admission_type VARCHAR(30) NOT NULL DEFAULT 'PLANNED',
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ADMITTED',
    admitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    discharged_at TIMESTAMP NULL,
    CONSTRAINT fk_adm_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_adm_doctor FOREIGN KEY (admitting_doctor_id) REFERENCES doctors(id),
    CONSTRAINT fk_adm_bed FOREIGN KEY (bed_id) REFERENCES hospital_beds(id),
    CONSTRAINT chk_adm_status CHECK (status IN ('ADMITTED','DISCHARGED'))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS discharges (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    discharge_code VARCHAR(32) NOT NULL UNIQUE,
    admission_id BIGINT NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    discharged_by_doctor_id BIGINT NOT NULL,
    bed_id BIGINT NOT NULL,
    discharge_summary TEXT NOT NULL,
    follow_up_instructions TEXT NULL,
    room_days INT NOT NULL DEFAULT 1,
    room_total_charge DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    discharged_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_dis_adm FOREIGN KEY (admission_id) REFERENCES admissions(id) ON DELETE CASCADE,
    CONSTRAINT fk_dis_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_dis_doctor FOREIGN KEY (discharged_by_doctor_id) REFERENCES doctors(id),
    CONSTRAINT fk_dis_bed FOREIGN KEY (bed_id) REFERENCES hospital_beds(id)
) ENGINE=InnoDB;

-- 7. Advanced Emergency Response Assignments & Ambulance Coordination
CREATE TABLE IF NOT EXISTS emergency_assignments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    emergency_case_id BIGINT NOT NULL,
    doctor_id BIGINT NULL,
    bed_id BIGINT NULL,
    ambulance_unit VARCHAR(60) NULL,
    ambulance_eta_minutes INT NULL,
    dispatch_status VARCHAR(30) NOT NULL DEFAULT 'DISPATCHED',
    escalation_level VARCHAR(30) NOT NULL DEFAULT 'L1_STANDARD',
    response_notes VARCHAR(500) NULL,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    arrived_at TIMESTAMP NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_ea_case FOREIGN KEY (emergency_case_id) REFERENCES emergency_cases(id) ON DELETE CASCADE,
    CONSTRAINT fk_ea_doc FOREIGN KEY (doctor_id) REFERENCES doctors(id) ON DELETE SET NULL,
    CONSTRAINT fk_ea_bed FOREIGN KEY (bed_id) REFERENCES hospital_beds(id) ON DELETE SET NULL
) ENGINE=InnoDB;

-- 8. Laboratory Management
CREATE TABLE IF NOT EXISTS lab_tests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    test_code VARCHAR(32) NOT NULL UNIQUE,
    test_name VARCHAR(180) NOT NULL,
    category VARCHAR(80) NOT NULL,
    sample_type VARCHAR(60) NOT NULL,
    standard_fee DECIMAL(10,2) NOT NULL,
    reference_range VARCHAR(180) NOT NULL,
    turnaround_hours INT NOT NULL DEFAULT 6,
    is_active BOOLEAN NOT NULL DEFAULT TRUE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS lab_reports (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    lab_report_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    lab_test_id BIGINT NOT NULL,
    medical_record_id BIGINT NULL,
    medical_report_id BIGINT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED',
    sample_barcode VARCHAR(40) NULL,
    result_summary TEXT NULL,
    abnormality_flag VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    document_filename VARCHAR(255) NULL,
    document_storage_path VARCHAR(500) NULL,
    document_mime_type VARCHAR(100) NULL,
    document_content LONGBLOB NULL,
    doctor_review_notes VARCHAR(500) NULL,
    requested_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    collected_at TIMESTAMP NULL,
    uploaded_at TIMESTAMP NULL,
    reviewed_at TIMESTAMP NULL,
    CONSTRAINT fk_lr_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_lr_doctor FOREIGN KEY (doctor_id) REFERENCES doctors(id),
    CONSTRAINT fk_lr_test FOREIGN KEY (lab_test_id) REFERENCES lab_tests(id),
    CONSTRAINT fk_lr_mr FOREIGN KEY (medical_record_id) REFERENCES medical_records(id) ON DELETE SET NULL,
    CONSTRAINT fk_lr_rep FOREIGN KEY (medical_report_id) REFERENCES medical_reports(id) ON DELETE SET NULL,
    CONSTRAINT chk_lr_status CHECK (status IN ('REQUESTED','SAMPLE_COLLECTED','PROCESSING','UPLOADED','DOCTOR_REVIEWED')),
    INDEX idx_lr_patient (patient_id, requested_at DESC)
) ENGINE=InnoDB;

-- 9. Pharmacy Inventory & Transactions
CREATE TABLE IF NOT EXISTS pharmacy_inventory (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    medicine_id BIGINT NOT NULL,
    category VARCHAR(80) NOT NULL,
    batch_number VARCHAR(64) NOT NULL UNIQUE,
    stock_quantity INT NOT NULL,
    reorder_level INT NOT NULL DEFAULT 25,
    expiry_date DATE NOT NULL,
    supplier_name VARCHAR(120) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_pi_med FOREIGN KEY (medicine_id) REFERENCES medicines(id),
    CONSTRAINT chk_pi_stock CHECK (stock_quantity >= 0),
    INDEX idx_pi_expiry (expiry_date)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS medicine_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    transaction_code VARCHAR(32) NOT NULL UNIQUE,
    inventory_id BIGINT NOT NULL,
    medicine_id BIGINT NOT NULL,
    prescription_id BIGINT NULL,
    patient_id BIGINT NULL,
    billing_id BIGINT NULL,
    transaction_type VARCHAR(30) NOT NULL,
    quantity_delta INT NOT NULL,
    unit_price DECIMAL(10,2) NOT NULL,
    total_amount DECIMAL(12,2) NOT NULL,
    performed_by_user_id BIGINT NOT NULL,
    notes VARCHAR(255) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mt_inv FOREIGN KEY (inventory_id) REFERENCES pharmacy_inventory(id),
    CONSTRAINT fk_mt_med FOREIGN KEY (medicine_id) REFERENCES medicines(id),
    CONSTRAINT fk_mt_rx FOREIGN KEY (prescription_id) REFERENCES prescriptions(id) ON DELETE SET NULL,
    CONSTRAINT fk_mt_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE SET NULL,
    CONSTRAINT fk_mt_bill FOREIGN KEY (billing_id) REFERENCES billing(id) ON DELETE SET NULL,
    CONSTRAINT fk_mt_user FOREIGN KEY (performed_by_user_id) REFERENCES users(id)
) ENGINE=InnoDB;

-- 10. Nurse Management & Medication Administration Records (MAR)
CREATE TABLE IF NOT EXISTS nurses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    nurse_code VARCHAR(32) NOT NULL UNIQUE,
    department VARCHAR(100) NOT NULL,
    ward_assigned VARCHAR(80) NOT NULL,
    license_number VARCHAR(64) NOT NULL UNIQUE,
    shift_status VARCHAR(20) NOT NULL DEFAULT 'ON_DUTY',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_nurse_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT chk_nurse_shift CHECK (shift_status IN ('ON_DUTY','BREAK','OFF_DUTY'))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS nurse_assignments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    nurse_id BIGINT NOT NULL,
    patient_id BIGINT NOT NULL,
    care_schedule VARCHAR(255) NOT NULL,
    doctor_instructions TEXT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_na_nurse FOREIGN KEY (nurse_id) REFERENCES nurses(id) ON DELETE CASCADE,
    CONSTRAINT fk_na_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS medication_administration (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    mar_code VARCHAR(32) NOT NULL UNIQUE,
    patient_id BIGINT NOT NULL,
    nurse_id BIGINT NOT NULL,
    prescription_id BIGINT NULL,
    medicine_id BIGINT NOT NULL,
    dosage_given VARCHAR(80) NOT NULL,
    route VARCHAR(40) NOT NULL DEFAULT 'ORAL',
    status VARCHAR(20) NOT NULL DEFAULT 'ADMINISTERED',
    clinical_notes VARCHAR(255) NULL,
    administered_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_mar_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_mar_nurse FOREIGN KEY (nurse_id) REFERENCES nurses(id),
    CONSTRAINT fk_mar_rx FOREIGN KEY (prescription_id) REFERENCES prescriptions(id) ON DELETE SET NULL,
    CONSTRAINT fk_mar_med FOREIGN KEY (medicine_id) REFERENCES medicines(id)
) ENGINE=InnoDB;

-- 11. Telemedicine WebRTC Consultation Sessions
CREATE TABLE IF NOT EXISTS telemedicine_sessions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_code VARCHAR(32) NOT NULL UNIQUE,
    appointment_id BIGINT NULL,
    patient_id BIGINT NOT NULL,
    doctor_id BIGINT NOT NULL,
    scheduled_at TIMESTAMP NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    meeting_mode VARCHAR(30) NOT NULL DEFAULT 'WEBRTC_P2P',
    doctor_offer_sdp TEXT NULL,
    patient_answer_sdp TEXT NULL,
    ice_candidates_json TEXT NULL,
    doctor_ice_candidates_json TEXT NULL,
    patient_ice_candidates_json TEXT NULL,
    consultation_notes TEXT NULL,
    follow_up_at TIMESTAMP NULL,
    started_at TIMESTAMP NULL,
    ended_at TIMESTAMP NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tm_appt FOREIGN KEY (appointment_id) REFERENCES appointments(id) ON DELETE SET NULL,
    CONSTRAINT fk_tm_patient FOREIGN KEY (patient_id) REFERENCES patients(id) ON DELETE CASCADE,
    CONSTRAINT fk_tm_doctor FOREIGN KEY (doctor_id) REFERENCES doctors(id),
    CONSTRAINT chk_tm_status CHECK (status IN ('SCHEDULED','WAITING_ROOM','IN_CALL','COMPLETED','CANCELLED'))
) ENGINE=InnoDB;

-- Upgrade existing Phase 2 tables if upgrading from earlier Phase 2 schema
DELIMITER $$
DROP PROCEDURE IF EXISTS dhms_add_col_if_missing$$
CREATE PROCEDURE dhms_add_col_if_missing(
    IN tbl_name VARCHAR(64),
    IN col_name VARCHAR(64),
    IN col_def VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = tbl_name
          AND COLUMN_NAME = col_name
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE ', tbl_name, ' ADD COLUMN ', col_name, ' ', col_def);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

CALL dhms_add_col_if_missing('lab_reports', 'document_content', 'LONGBLOB NULL');
CALL dhms_add_col_if_missing('telemedicine_sessions', 'doctor_ice_candidates_json', 'TEXT NULL');
CALL dhms_add_col_if_missing('telemedicine_sessions', 'patient_ice_candidates_json', 'TEXT NULL');
DROP PROCEDURE IF EXISTS dhms_add_col_if_missing;
