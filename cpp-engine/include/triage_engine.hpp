#ifndef DHMS_TRIAGE_ENGINE_HPP
#define DHMS_TRIAGE_ENGINE_HPP

#include <string>
#include <vector>

namespace dhms {

struct VitalSignsInput {
    int heart_rate = 80;
    int systolic_bp = 120;
    int spo2 = 98;
    double temperature_c = 37.0;
    int age = 35;
    std::string consciousness_level = "ALERT"; // ALERT, VERBAL, PAIN, UNRESPONSIVE
    bool chest_pain = false;
    bool severe_bleeding = false;
    bool respiratory_distress = false;
};

struct TriageAssessment {
    int priority_score = 0;         // 0 to 100 (advisory)
    std::string severity_level;     // CRITICAL, HIGH, MODERATE, LOW
    std::string rationale;
    bool advisory_only = true;      // Clinical authority remains strictly with licensed physicians
};

struct DoctorLoadCandidate {
    long long doctor_id = 0;
    int active_emergency_cases = 0;
    bool emergency_duty = false;
    std::string availability_status; // AVAILABLE, IN_CONSULTATION, ON_EMERGENCY, OFF_DUTY
};

TriageAssessment evaluate_triage_acuity(const VitalSignsInput& input);

long long recommend_emergency_doctor(const std::vector<DoctorLoadCandidate>& candidates);

struct TelemetryTrendResult {
    bool anomaly_detected = false;
    double hr_zscore = 0.0;
    double spo2_delta = 0.0;
    std::string summary;
};

TelemetryTrendResult evaluate_vital_trend(const std::vector<double>& heart_rates, const std::vector<double>& spo2_series);

} // namespace dhms

#endif // DHMS_TRIAGE_ENGINE_HPP
