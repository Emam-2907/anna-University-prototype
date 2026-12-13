#include "triage_engine.hpp"

#include <algorithm>
#include <cctype>
#include <cmath>
#include <iostream>
#include <numeric>
#include <queue>
#include <sstream>
#include <stdexcept>

namespace dhms {

namespace {

std::string to_upper(std::string value) {
    std::transform(value.begin(), value.end(), value.begin(),
                   [](unsigned char c) { return static_cast<char>(std::toupper(c)); });
    return value;
}

std::string escape_json(const std::string& s) {
    std::ostringstream out;
    for (char c : s) {
        switch (c) {
            case '"': out << "\\\""; break;
            case '\\': out << "\\\\"; break;
            case '\n': out << "\\n"; break;
            case '\r': out << "\\r"; break;
            case '\t': out << "\\t"; break;
            default: out << c; break;
        }
    }
    return out.str();
}

} // namespace

TriageAssessment evaluate_triage_acuity(const VitalSignsInput& input) {
    int score = 10;
    std::vector<std::string> factors;

    // 1. Airway / Oxygenation (SpO2)
    if (input.spo2 > 0 && input.spo2 < 88) {
        score += 35;
        factors.push_back("Severe hypoxemia (SpO2 < 88%)");
    } else if (input.spo2 > 0 && input.spo2 < 93) {
        score += 22;
        factors.push_back("Moderate hypoxemia (SpO2 88-92%)");
    }

    // 2. Consciousness (AVPU scale)
    const std::string avpu = to_upper(input.consciousness_level);
    if (avpu == "UNRESPONSIVE") {
        score += 40;
        factors.push_back("Unresponsive neurological state");
    } else if (avpu == "PAIN") {
        score += 30;
        factors.push_back("Responds only to pain");
    } else if (avpu == "VERBAL") {
        score += 18;
        factors.push_back("Altered responsiveness (Verbal)");
    }

    // 3. Circulation / Blood Pressure
    if (input.systolic_bp > 0 && input.systolic_bp < 85) {
        score += 28;
        factors.push_back("Hypotensive shock risk (SBP < 85 mmHg)");
    } else if (input.systolic_bp >= 190) {
        score += 20;
        factors.push_back("Hypertensive crisis range (SBP >= 190 mmHg)");
    } else if (input.systolic_bp > 0 && input.systolic_bp < 100) {
        score += 12;
        factors.push_back("Borderline hypotension");
    }

    // 4. Heart Rate
    if (input.heart_rate > 0 && (input.heart_rate < 45 || input.heart_rate > 135)) {
        score += 22;
        factors.push_back("Critical heart rate arrhythmia range");
    } else if (input.heart_rate > 0 && (input.heart_rate < 55 || input.heart_rate > 115)) {
        score += 10;
        factors.push_back("Abnormal heart rate");
    }

    // 5. Core Temperature
    if (input.temperature_c >= 40.0 || (input.temperature_c > 0.0 && input.temperature_c <= 34.5)) {
        score += 16;
        factors.push_back("Extreme core temperature");
    } else if (input.temperature_c >= 38.5) {
        score += 6;
        factors.push_back("High fever");
    }

    // 6. Red-flag symptoms
    if (input.chest_pain) {
        score += 20;
        factors.push_back("Acute chest pain flag");
    }
    if (input.severe_bleeding) {
        score += 25;
        factors.push_back("Active severe hemorrhage flag");
    }
    if (input.respiratory_distress) {
        score += 20;
        factors.push_back("Acute respiratory distress flag");
    }

    // 7. Age vulnerability modifier
    if (input.age >= 75 || (input.age >= 0 && input.age <= 2)) {
        score += 6;
        factors.push_back("High-risk age group");
    }

    score = std::clamp(score, 0, 100);

    TriageAssessment result;
    result.priority_score = score;
    result.advisory_only = true;

    if (score >= 75) {
        result.severity_level = "CRITICAL";
    } else if (score >= 50) {
        result.severity_level = "HIGH";
    } else if (score >= 28) {
        result.severity_level = "MODERATE";
    } else {
        result.severity_level = "LOW";
    }

    if (factors.empty()) {
        result.rationale = "Baseline vitals stable; clinical physician verification required.";
    } else {
        std::ostringstream oss;
        for (size_t i = 0; i < factors.size(); ++i) {
            if (i > 0) oss << "; ";
            oss << factors[i];
        }
        result.rationale = oss.str();
    }

    return result;
}

long long recommend_emergency_doctor(const std::vector<DoctorLoadCandidate>& candidates) {
    struct RankedDoctor {
        int rank_penalty;
        int active_cases;
        long long id;
        bool operator>(const RankedDoctor& other) const {
            if (rank_penalty != other.rank_penalty) return rank_penalty > other.rank_penalty;
            if (active_cases != other.active_cases) return active_cases > other.active_cases;
            return id > other.id;
        }
    };

    std::priority_queue<RankedDoctor, std::vector<RankedDoctor>, std::greater<RankedDoctor>> pq;
    for (const auto& doc : candidates) {
        const std::string status = to_upper(doc.availability_status);
        if (status == "OFF_DUTY") {
            continue;
        }
        int penalty = 0;
        if (!doc.emergency_duty) penalty += 100;
        if (status == "AVAILABLE") penalty += 0;
        else if (status == "ON_EMERGENCY") penalty += 20;
        else penalty += 50;
        pq.push(RankedDoctor{penalty, doc.active_emergency_cases, doc.doctor_id});
    }

    if (pq.empty()) {
        return -1;
    }
    return pq.top().id;
}

TelemetryTrendResult evaluate_vital_trend(const std::vector<double>& heart_rates, const std::vector<double>& spo2_series) {
    TelemetryTrendResult res;
    if (heart_rates.size() >= 3) {
        double sum = std::accumulate(heart_rates.begin(), heart_rates.end() - 1, 0.0);
        double mean = sum / static_cast<double>(heart_rates.size() - 1);
        double sq = 0.0;
        for (size_t i = 0; i + 1 < heart_rates.size(); ++i) {
            double d = heart_rates[i] - mean;
            sq += d * d;
        }
        double stddev = std::sqrt(sq / static_cast<double>(heart_rates.size() - 1));
        double latest = heart_rates.back();
        if (stddev > 0.5) {
            res.hr_zscore = (latest - mean) / stddev;
        }
        if (std::abs(res.hr_zscore) >= 2.5) {
            res.anomaly_detected = true;
        }
    }
    if (spo2_series.size() >= 2) {
        res.spo2_delta = spo2_series.back() - spo2_series.front();
        if (res.spo2_delta <= -4.0 || spo2_series.back() < 92.0) {
            res.anomaly_detected = true;
        }
    }
    res.summary = res.anomaly_detected
        ? "Advisory telemetry shift detected; clinical verification recommended."
        : "Vital telemetry within baseline variance.";
    return res;
}

} // namespace dhms

#ifndef DHMS_TESTING
int main(int argc, char* argv[]) {
    // CLI protocol invoked by Spring Boot CppTriageBridge:
    // triage_engine score <hr> <sbp> <spo2> <tempC> <age> <avpu> <chestPain:0|1> <bleeding:0|1> <distress:0|1>
    if (argc >= 11 && std::string(argv[1]) == "score") {
        try {
            dhms::VitalSignsInput input;
            input.heart_rate = std::stoi(argv[2]);
            input.systolic_bp = std::stoi(argv[3]);
            input.spo2 = std::stoi(argv[4]);
            input.temperature_c = std::stod(argv[5]);
            input.age = std::stoi(argv[6]);
            input.consciousness_level = argv[7];
            input.chest_pain = (std::stoi(argv[8]) != 0);
            input.severe_bleeding = (std::stoi(argv[9]) != 0);
            input.respiratory_distress = (std::stoi(argv[10]) != 0);

            const auto res = dhms::evaluate_triage_acuity(input);
            std::cout << "{"
                      << "\"priorityScore\":" << res.priority_score << ","
                      << "\"severityLevel\":\"" << dhms::escape_json(res.severity_level) << "\","
                      << "\"rationale\":\"" << dhms::escape_json(res.rationale) << "\","
                      << "\"advisoryOnly\":true"
                      << "}\n";
            return 0;
        } catch (const std::exception& ex) {
            std::cerr << "{\"error\":\"" << dhms::escape_json(ex.what()) << "\"}\n";
            return 2;
        }
    }

    std::cerr << "Usage: triage_engine score <hr> <sbp> <spo2> <tempC> <age> <avpu> <chestPain> <bleeding> <distress>\n";
    return 1;
}
#endif
