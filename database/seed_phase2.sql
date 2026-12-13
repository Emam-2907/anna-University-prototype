-- ============================================================================
-- DHMS Phase 2 Reference Seed Data
-- Hospital Beds, Laboratory Test Catalog, Pharmacy Inventory, ROLE_NURSE
-- ============================================================================

USE dhms_phase1;

INSERT IGNORE INTO roles (name, description) VALUES
('ROLE_NURSE', 'Registered nurse with access to assigned patient vitals, care schedules, MAR, and emergency alerts');

INSERT IGNORE INTO hospital_beds (bed_code, ward_type, ward_name, floor_number, daily_rate, status) VALUES
('ICU-101', 'ICU', 'Cardiac & Critical Care ICU', '1st Floor', 6500.00, 'AVAILABLE'),
('ICU-102', 'ICU', 'Cardiac & Critical Care ICU', '1st Floor', 6500.00, 'AVAILABLE'),
('ICU-103', 'ICU', 'Neuro & Trauma ICU', '1st Floor', 7000.00, 'AVAILABLE'),
('EMG-201', 'EMERGENCY', 'Emergency Trauma Bay A', 'Ground Floor', 3200.00, 'AVAILABLE'),
('EMG-202', 'EMERGENCY', 'Emergency Trauma Bay B', 'Ground Floor', 3200.00, 'AVAILABLE'),
('EMG-203', 'EMERGENCY', 'Acute Observation Bay', 'Ground Floor', 2800.00, 'AVAILABLE'),
('GEN-301', 'GENERAL_WARD', 'General Medicine Ward A', '3rd Floor', 1500.00, 'AVAILABLE'),
('GEN-302', 'GENERAL_WARD', 'General Medicine Ward A', '3rd Floor', 1500.00, 'AVAILABLE'),
('GEN-303', 'GENERAL_WARD', 'General Medicine Ward B', '3rd Floor', 1500.00, 'AVAILABLE'),
('GEN-304', 'GENERAL_WARD', 'Surgical Recovery Ward', '3rd Floor', 1800.00, 'AVAILABLE');

INSERT IGNORE INTO lab_tests (test_code, test_name, category, sample_type, standard_fee, reference_range, turnaround_hours, is_active) VALUES
('LAB-CBC', 'Complete Blood Count (CBC)', 'HEMATOLOGY', 'EDTA Whole Blood', 350.00, 'WBC 4.0-11.0 x10^9/L, Hb 12.0-17.0 g/dL', 4, TRUE),
('LAB-LIPID', 'Lipid Profile', 'BIOCHEMISTRY', 'Serum (Fasting)', 650.00, 'Total Chol <200 mg/dL, LDL <100 mg/dL', 6, TRUE),
('LAB-HBA1C', 'Glycated Hemoglobin (HbA1c)', 'BIOCHEMISTRY', 'EDTA Whole Blood', 550.00, '< 5.7% Normal, >= 6.5% Diabetic range', 6, TRUE),
('LAB-TROP', 'High-Sensitivity Troponin-I', 'CARDIOLOGY', 'Serum / Heparin Plasma', 1200.00, '< 14 ng/L', 1, TRUE),
('LAB-LFT', 'Liver Function Test (LFT)', 'BIOCHEMISTRY', 'Serum', 700.00, 'ALT 7-56 U/L, AST 10-40 U/L', 6, TRUE),
('LAB-CXR', 'Digital Chest X-Ray (PA View)', 'RADIOLOGY', 'Imaging', 500.00, 'Clear lung fields & normal cardiomediastinal contour', 2, TRUE);
