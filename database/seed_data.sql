-- ============================================================================
-- Digital Healthcare Management System (DHMS) - Phase 1
-- Reference Seed Data (Roles & Pharmacy Medicine Catalog)
-- ============================================================================

USE dhms_phase1;

INSERT IGNORE INTO roles (name, description) VALUES
('ROLE_PATIENT', 'Patient user with access to personal records, appointments, billing, and consents'),
('ROLE_DOCTOR', 'Licensed medical doctor with clinical access to authorized patient records and emergency triage'),
('ROLE_ADMIN', 'Hospital administration and staff role');

INSERT IGNORE INTO medicines (medicine_code, generic_name, brand_name, dosage_form, strength, unit_price, safety_warnings, is_active) VALUES
('MED-001', 'Paracetamol', 'Dolo 650', 'Tablet', '650 mg', 3.50, 'Max 4g/day; monitor hepatic impairment', TRUE),
('MED-002', 'Amoxicillin + Clavulanic Acid', 'Augmentin 625', 'Tablet', '625 mg', 22.00, 'Check penicillin allergy before prescribing', TRUE),
('MED-003', 'Metformin', 'Glycomet 500', 'Tablet', '500 mg', 4.20, 'Check renal function (eGFR) periodically', TRUE),
('MED-004', 'Amlodipine', 'Amlong 5', 'Tablet', '5 mg', 5.80, 'Monitor blood pressure and peripheral edema', TRUE),
('MED-005', 'Atorvastatin', 'Atorva 10', 'Tablet', '10 mg', 8.50, 'Take at night; monitor liver enzymes if symptomatic', TRUE),
('MED-006', 'Pantoprazole', 'Pan 40', 'Tablet', '40 mg', 7.00, 'Take 30 minutes before breakfast', TRUE),
('MED-007', 'Azithromycin', 'Azithral 500', 'Tablet', '500 mg', 24.50, 'Monitor QT prolongation risk with cardiac history', TRUE),
('MED-008', 'Salbutamol', 'Asthalin Inhaler', 'Inhaler', '100 mcg/puff', 165.00, 'Rescue bronchodilator; instruct proper spacer technique', TRUE),
('MED-009', 'Cetirizine', 'Cetzine 10', 'Tablet', '10 mg', 3.00, 'May cause mild drowsiness', TRUE),
('MED-010', 'Oral Rehydration Salts', 'Electral', 'Sachet', '21.8 g', 22.00, 'Dissolve entire sachet in 1L clean drinking water', TRUE);
