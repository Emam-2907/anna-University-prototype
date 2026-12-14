(function () {
    const I18N = window.DHMS_I18N;
    const API = window.DHMS_API;
    const session = API.requireRole(["ROLE_DOCTOR", "ROLE_NURSE", "ROLE_ADMIN"]);
    if (!session) return;

    I18N.mountLanguageSelector(document.getElementById("lang-switcher"));
    I18N.applyTranslations();

    const backLink = document.getElementById("em-back-link");
    if (backLink) {
        backLink.href = session.role === "ROLE_NURSE" ? "/nurse-dashboard.html"
            : session.role === "ROLE_ADMIN" ? "/admin-dashboard.html" : "/doctor-dashboard.html";
    }

    document.getElementById("logout-btn").addEventListener("click", API.logout);
    document.getElementById("refresh-btn").addEventListener("click", loadAll);

    let doctors = [];
    let cases = [];
    let dispatches = [];
    let beds = [];

    I18N.onLanguageChange(() => renderAll());

    async function loadAll() {
        try {
            const [c, d, disp, bedData] = await Promise.all([
                API.request("/api/emergency/cases"),
                API.request("/api/emergency/doctors"),
                API.request("/api/emergency/dispatch"),
                API.request("/api/beds")
            ]);
            cases = c || [];
            doctors = d || [];
            dispatches = disp || [];
            beds = (bedData?.beds || []).filter(b => b.status === "AVAILABLE" && (b.wardType === "EMERGENCY" || b.wardType === "ICU"));
            renderAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    function renderAll() {
        const docSel = document.getElementById("em-pref-doc");
        docSel.innerHTML = `<option value="">Auto-recommend available emergency doctor</option>` +
            doctors.map(d => `<option value="${d.doctorId}">Dr. ${API.esc(d.fullName)} (${API.esc(d.department)}) [${API.esc(I18N.tEnum(d.availabilityStatus))}]</option>`).join("");

        document.getElementById("dsp-case").innerHTML = cases.length
            ? cases.map(c => `<option value="${c.id}">${API.esc(c.caseCode)} – ${API.esc(c.patientName)} (${API.esc(c.severityLevel)})</option>`).join("")
            : `<option value="">No active cases</option>`;

        document.getElementById("dsp-bed").innerHTML = `<option value="">No bed reserved</option>` +
            beds.map(b => `<option value="${b.id}">${API.esc(b.bedCode)} – ${API.esc(b.wardName)} (${API.esc(b.wardType)})</option>`).join("");

        document.getElementById("em-doctors-table").innerHTML = doctors.length
            ? `<table><thead><tr><th>Doctor</th><th>Department</th><th>Emergency Duty</th><th>Status</th></tr></thead><tbody>` +
              doctors.map(d => `<tr>
                  <td><strong>Dr. ${API.esc(d.fullName)}</strong><br><small>${API.esc(d.specialization)}</small></td>
                  <td>${API.esc(d.department)}</td>
                  <td>${d.emergencyDuty ? `<span class="badge badge-danger">ON ROSTER</span>` : `<span class="badge badge-neutral">Standby</span>`}</td>
                  <td><span class="badge ${d.availabilityStatus === "AVAILABLE" ? "badge-success" : "badge-warn"}">${API.esc(I18N.tEnum(d.availabilityStatus))}</span></td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No doctors registered.</div>`;

        document.getElementById("em-cases-table").innerHTML = cases.length
            ? `<table><thead><tr><th>Case</th><th>Patient</th><th>Vitals</th><th>${API.esc(I18N.t("em.score"))}</th><th>${API.esc(I18N.t("em.severity"))}</th><th>Assigned Doctor</th><th>Status</th><th>Clinician Control</th></tr></thead><tbody>` +
              cases.map(c => `<tr>
                  <td><strong>${API.esc(c.caseCode)}</strong><br><small>${API.esc(API.formatDateTime(c.registeredAt))}</small></td>
                  <td><strong>${API.esc(c.patientName)}</strong> (${c.age}y, ${API.esc(c.bloodGroup)})<br><small>${API.esc(c.symptoms)}</small></td>
                  <td>HR ${c.heartRate ?? "-"} | BP ${c.systolicBp ?? "-"} | SpO2 ${c.spo2 ?? "-"}% | ${c.consciousnessLevel}</td>
                  <td><strong>${c.priorityScore}/100</strong><br><small>${API.esc(API.formatToken(c.priorityEngineSource))}</small></td>
                  <td><span class="badge ${c.severityLevel === "CRITICAL" ? "badge-danger" : c.severityLevel === "HIGH" ? "badge-warn" : "badge-info"}">${API.esc(I18N.tEnum(c.severityLevel))}</span></td>
                  <td>${c.assignedDoctorName ? "Dr. " + API.esc(c.assignedDoctorName) : "Unassigned"}</td>
                  <td><span class="badge badge-neutral">${API.esc(API.formatToken(c.status))}</span></td>
                  <td>
                      <select class="em-status-sel" data-id="${c.id}" style="width:auto;margin-bottom:0.3rem;">
                          <option value="REGISTERED" ${c.status === "REGISTERED" ? "selected" : ""}>Registered</option>
                          <option value="TRIAGED" ${c.status === "TRIAGED" ? "selected" : ""}>Triaged</option>
                          <option value="IN_TREATMENT" ${c.status === "IN_TREATMENT" ? "selected" : ""}>In Treatment</option>
                          <option value="STABILIZED" ${c.status === "STABILIZED" ? "selected" : ""}>Stabilized</option>
                          <option value="TRANSFERRED" ${c.status === "TRANSFERRED" ? "selected" : ""}>Transferred</option>
                          <option value="DISCHARGED" ${c.status === "DISCHARGED" ? "selected" : ""}>Discharged</option>
                      </select>
                      <select class="em-override-sel" data-id="${c.id}" style="width:auto;">
                          <option value="">Override Severity...</option>
                          <option value="CRITICAL">CRITICAL</option>
                          <option value="HIGH">HIGH</option>
                          <option value="MODERATE">MODERATE</option>
                          <option value="LOW">LOW</option>
                      </select>
                  </td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No emergency cases registered.</div>`;

        document.getElementById("em-dispatch-table").innerHTML = dispatches.length
            ? `<table><thead><tr><th>Case</th><th>Ambulance / ETA</th><th>Bed</th><th>Dispatch</th><th>Escalation</th></tr></thead><tbody>` +
              dispatches.map(d => `<tr>
                  <td><strong>${API.esc(d.emergencyCase?.caseCode || "-")}</strong></td>
                  <td>${API.esc(d.ambulanceUnit || "Walk-in")} (${d.ambulanceEtaMinutes ?? "-"}m)</td>
                  <td>${API.esc(d.bed?.bedCode || "Unassigned")}</td>
                  <td><span class="badge badge-info">${API.esc(API.formatToken(d.dispatchStatus))}</span></td>
                  <td><span class="badge ${d.escalationLevel === "L3_CRITICAL_ESCALATION" ? "badge-danger" : "badge-warn"}">${API.esc(API.formatToken(d.escalationLevel))}</span></td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No ambulance/bed dispatches recorded yet.</div>`;

        document.querySelectorAll(".em-status-sel").forEach(sel => {
            sel.addEventListener("change", async () => {
                await updateEmergency(sel.dataset.id, sel.value, null);
            });
        });

        document.querySelectorAll(".em-override-sel").forEach(sel => {
            sel.addEventListener("change", async () => {
                if (!sel.value) return;
                const rowStatus = sel.parentElement.querySelector(".em-status-sel").value;
                await updateEmergency(sel.dataset.id, rowStatus, sel.value);
            });
        });
    }

    async function updateEmergency(caseId, status, overrideSeverity) {
        try {
            await API.request(`/api/emergency/cases/${caseId}`, {
                method: "PUT",
                body: JSON.stringify({ status, clinicianOverrideSeverity: overrideSeverity || null })
            });
            API.showToast("Emergency case updated.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    document.getElementById("emergency-register-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const prefDoc = document.getElementById("em-pref-doc").value;
        const optNum = (id) => {
            const raw = document.getElementById(id).value;
            return raw !== "" && raw !== null ? Number(raw) : null;
        };
        try {
            await API.request("/api/emergency/cases", {
                method: "POST",
                body: JSON.stringify({
                    patientName: document.getElementById("em-name").value.trim(),
                    contactPhone: document.getElementById("em-phone").value.trim(),
                    age: Number(document.getElementById("em-age").value),
                    bloodGroup: document.getElementById("em-blood").value,
                    symptoms: document.getElementById("em-symptoms").value.trim(),
                    heartRate: optNum("em-hr"),
                    systolicBp: optNum("em-sbp"),
                    spo2: optNum("em-spo2"),
                    temperatureC: optNum("em-temp"),
                    consciousnessLevel: document.getElementById("em-avpu").value,
                    chestPain: document.getElementById("em-chest").checked,
                    severeBleeding: document.getElementById("em-bleed").checked,
                    respiratoryDistress: document.getElementById("em-resp").checked,
                    preferredDoctorId: prefDoc ? Number(prefDoc) : null
                })
            });
            e.target.reset();
            API.showToast("Emergency case triaged and queued.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("emergency-dispatch-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const caseId = document.getElementById("dsp-case").value;
        const bedId = document.getElementById("dsp-bed").value;
        if (!caseId) return;
        try {
            await API.request("/api/emergency/dispatch", {
                method: "POST",
                body: JSON.stringify({
                    emergencyCaseId: Number(caseId),
                    bedId: bedId ? Number(bedId) : null,
                    ambulanceUnit: document.getElementById("dsp-amb").value.trim(),
                    ambulanceEtaMinutes: Number(document.getElementById("dsp-eta").value || 0),
                    dispatchStatus: document.getElementById("dsp-status").value,
                    escalationLevel: document.getElementById("dsp-esc").value,
                    responseNotes: document.getElementById("dsp-notes").value.trim()
                })
            });
            API.showToast("Emergency dispatch & escalation recorded.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    loadAll();
})();
