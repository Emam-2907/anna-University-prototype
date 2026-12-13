#include "triage_engine.hpp"

#include <cassert>
#include <iostream>
#include <vector>

int main() {
    dhms::VitalSignsInput critical;
    critical.heart_rate = 148;
    critical.systolic_bp = 78;
    critical.spo2 = 85;
    critical.temperature_c = 39.2;
    critical.age = 68;
    critical.consciousness_level = "PAIN";
    critical.chest_pain = true;

    auto res1 = dhms::evaluate_triage_acuity(critical);
    assert(res1.severity_level == "CRITICAL");
    assert(res1.priority_score >= 75);
    assert(res1.advisory_only == true);

    dhms::VitalSignsInput stable;
    stable.heart_rate = 74;
    stable.systolic_bp = 118;
    stable.spo2 = 99;
    stable.temperature_c = 36.8;
    stable.age = 29;
    stable.consciousness_level = "ALERT";

    auto res2 = dhms::evaluate_triage_acuity(stable);
    assert(res2.severity_level == "LOW");
    assert(res2.priority_score < 28);

    std::vector<dhms::DoctorLoadCandidate> docs = {
        {101, 2, false, "AVAILABLE"},
        {102, 3, true, "AVAILABLE"},
        {103, 1, true, "AVAILABLE"},
        {104, 0, true, "OFF_DUTY"}
    };
    long long chosen = dhms::recommend_emergency_doctor(docs);
    assert(chosen == 103);

    std::cout << "All C++ triage engine unit tests passed.\n";
    return 0;
}
