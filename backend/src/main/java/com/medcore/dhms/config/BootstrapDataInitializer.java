package com.medcore.dhms.config;

import com.medcore.dhms.entity.*;
import com.medcore.dhms.repository.*;
import com.medcore.dhms.service.DemoScenarioService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Component
public class BootstrapDataInitializer implements CommandLineRunner {

    private final RoleRepository roleRepository;
    private final MedicineRepository medicineRepository;
    private final HospitalBedRepository hospitalBedRepository;
    private final LabTestRepository labTestRepository;
    private final PharmacyInventoryRepository pharmacyInventoryRepository;
    private final DemoScenarioService demoScenarioService;
    private final boolean autoSeedDemo;

    public BootstrapDataInitializer(
            RoleRepository roleRepository,
            MedicineRepository medicineRepository,
            HospitalBedRepository hospitalBedRepository,
            LabTestRepository labTestRepository,
            PharmacyInventoryRepository pharmacyInventoryRepository,
            DemoScenarioService demoScenarioService,
            @Value("${dhms.demo.auto-seed:false}") boolean autoSeedDemo) {
        this.roleRepository = roleRepository;
        this.medicineRepository = medicineRepository;
        this.hospitalBedRepository = hospitalBedRepository;
        this.labTestRepository = labTestRepository;
        this.pharmacyInventoryRepository = pharmacyInventoryRepository;
        this.demoScenarioService = demoScenarioService;
        this.autoSeedDemo = autoSeedDemo;
    }

    @Override
    @Transactional
    public void run(String... args) {
        ensureRole("ROLE_PATIENT", "Patient user with access to personal records, appointments, billing, and consents");
        ensureRole("ROLE_DOCTOR", "Licensed medical doctor with clinical access to authorized patient records and emergency triage");
        ensureRole("ROLE_NURSE", "Registered nurse with access to assigned patient vitals, care schedules, MAR, and emergency alerts");
        ensureRole("ROLE_ADMIN", "Hospital administration and operations role with analytics, bed, lab, pharmacy, and security oversight");

        if (medicineRepository.count() == 0) {
            List<Medicine> catalog = List.of(
                    med("MED-001", "Paracetamol", "Dolo 650", "Tablet", "650 mg", "3.50", "Max 4g/day; monitor hepatic impairment"),
                    med("MED-002", "Amoxicillin + Clavulanic Acid", "Augmentin 625", "Tablet", "625 mg", "22.00", "Check penicillin allergy before prescribing"),
                    med("MED-003", "Metformin", "Glycomet 500", "Tablet", "500 mg", "4.20", "Monitor renal function (eGFR) periodically"),
                    med("MED-004", "Amlodipine", "Amlong 5", "Tablet", "5 mg", "5.80", "Monitor blood pressure and peripheral edema"),
                    med("MED-005", "Atorvastatin", "Atorva 10", "Tablet", "10 mg", "8.50", "Take at night; monitor liver enzymes if symptomatic"),
                    med("MED-006", "Pantoprazole", "Pan 40", "Tablet", "40 mg", "7.00", "Take 30 minutes before breakfast"),
                    med("MED-007", "Azithromycin", "Azithral 500", "Tablet", "500 mg", "24.50", "Monitor QT prolongation risk with cardiac history"),
                    med("MED-008", "Salbutamol", "Asthalin Inhaler", "Inhaler", "100 mcg/puff", "165.00", "Rescue bronchodilator; instruct proper spacer technique"),
                    med("MED-009", "Cetirizine", "Cetzine 10", "Tablet", "10 mg", "3.00", "May cause mild drowsiness"),
                    med("MED-010", "Oral Rehydration Salts", "Electral", "Sachet", "21.8 g", "22.00", "Dissolve entire sachet in 1L clean drinking water")
            );
            medicineRepository.saveAll(catalog);
        }

        if (hospitalBedRepository.count() == 0) {
            hospitalBedRepository.saveAll(List.of(
                    bed("ICU-101", "ICU", "Cardiac & Critical Care ICU", "1st Floor", "6500.00"),
                    bed("ICU-102", "ICU", "Cardiac & Critical Care ICU", "1st Floor", "6500.00"),
                    bed("ICU-103", "ICU", "Neuro & Trauma ICU", "1st Floor", "7000.00"),
                    bed("EMG-201", "EMERGENCY", "Emergency Trauma Bay A", "Ground Floor", "3200.00"),
                    bed("EMG-202", "EMERGENCY", "Emergency Trauma Bay B", "Ground Floor", "3200.00"),
                    bed("EMG-203", "EMERGENCY", "Acute Observation Bay", "Ground Floor", "2800.00"),
                    bed("GEN-301", "GENERAL_WARD", "General Medicine Ward A", "3rd Floor", "1500.00"),
                    bed("GEN-302", "GENERAL_WARD", "General Medicine Ward A", "3rd Floor", "1500.00"),
                    bed("GEN-303", "GENERAL_WARD", "General Medicine Ward B", "3rd Floor", "1500.00"),
                    bed("GEN-304", "GENERAL_WARD", "Surgical Recovery Ward", "3rd Floor", "1800.00")
            ));
        }

        if (labTestRepository.count() == 0) {
            labTestRepository.saveAll(List.of(
                    lab("LAB-CBC", "Complete Blood Count (CBC)", "HEMATOLOGY", "EDTA Whole Blood", "350.00", "WBC 4.0-11.0 x10^9/L, Hb 12.0-17.0 g/dL", 4),
                    lab("LAB-LIPID", "Lipid Profile", "BIOCHEMISTRY", "Serum (Fasting)", "650.00", "Total Chol <200 mg/dL, LDL <100 mg/dL", 6),
                    lab("LAB-HBA1C", "Glycated Hemoglobin (HbA1c)", "BIOCHEMISTRY", "EDTA Whole Blood", "550.00", "< 5.7% Normal, >= 6.5% Diabetic range", 6),
                    lab("LAB-TROP", "High-Sensitivity Troponin-I", "CARDIOLOGY", "Serum / Heparin Plasma", "1200.00", "< 14 ng/L", 1),
                    lab("LAB-LFT", "Liver Function Test (LFT)", "BIOCHEMISTRY", "Serum", "700.00", "ALT 7-56 U/L, AST 10-40 U/L", 6),
                    lab("LAB-CXR", "Digital Chest X-Ray (PA View)", "RADIOLOGY", "Imaging", "500.00", "Clear lung fields & normal cardiomediastinal contour", 2)
            ));
        }

        if (pharmacyInventoryRepository.count() == 0) {
            List<Medicine> meds = medicineRepository.findAll();
            int idx = 1;
            for (Medicine m : meds) {
                PharmacyInventory inv = new PharmacyInventory();
                inv.setMedicine(m);
                inv.setCategory(idx <= 2 ? "ANTIPYRETIC_ANTIBIOTIC" : idx <= 5 ? "CARDIOMETABOLIC" : "GENERAL_THERAPEUTIC");
                inv.setBatchNumber("BTH-2026-" + String.format("%03d", idx));
                inv.setStockQuantity(idx == 8 ? 18 : 200);
                inv.setReorderLevel(25);
                inv.setExpiryDate(LocalDate.now().plusMonths(idx == 10 ? 2 : 14));
                inv.setSupplierName("MedCore Central Pharma Supply");
                pharmacyInventoryRepository.save(inv);
                idx++;
            }
        }

        if (autoSeedDemo) {
            roleRepository.flush();
            medicineRepository.flush();
            hospitalBedRepository.flush();
            labTestRepository.flush();
            try {
                demoScenarioService.ensureJudgeDemoData("127.0.0.1", "Startup-AutoSeed");
            } catch (DataIntegrityViolationException ignoredConcurrentSeed) {
                // Another container instance seeded demo records concurrently
            }
        }
    }

    private void ensureRole(String name, String description) {
        if (roleRepository.findByName(name).isEmpty()) {
            roleRepository.save(new Role(name, description));
        }
    }

    private Medicine med(String code, String generic, String brand, String form, String strength, String price, String warnings) {
        Medicine m = new Medicine();
        m.setMedicineCode(code);
        m.setGenericName(generic);
        m.setBrandName(brand);
        m.setDosageForm(form);
        m.setStrength(strength);
        m.setUnitPrice(new BigDecimal(price));
        m.setSafetyWarnings(warnings);
        m.setActive(true);
        return m;
    }

    private HospitalBed bed(String code, String wardType, String wardName, String floor, String rate) {
        HospitalBed b = new HospitalBed();
        b.setBedCode(code);
        b.setWardType(wardType);
        b.setWardName(wardName);
        b.setFloorNumber(floor);
        b.setDailyRate(new BigDecimal(rate));
        b.setStatus("AVAILABLE");
        return b;
    }

    private LabTest lab(String code, String name, String category, String sample, String fee, String range, int tat) {
        LabTest t = new LabTest();
        t.setTestCode(code);
        t.setTestName(name);
        t.setCategory(category);
        t.setSampleType(sample);
        t.setStandardFee(new BigDecimal(fee));
        t.setReferenceRange(range);
        t.setTurnaroundHours(tat);
        t.setActive(true);
        return t;
    }
}
