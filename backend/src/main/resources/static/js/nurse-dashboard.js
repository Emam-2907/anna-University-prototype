(function () {
    const I18N = window.DHMS_I18N;
    const API = window.DHMS_API;
    const session = API.requireRole(["ROLE_NURSE"]);
    if (!session) return;

    I18N.mountLanguageSelector(document.getElementById("lang-switcher"));
    I18N.applyTranslations();

    document.getElementById("logout-btn").addEventListener("click", API.logout);
    document.getElementById("refresh-btn").addEventListener("click", loadAll);

    document.querySelectorAll(".nav-item").forEach(btn => {
        btn.addEventListener("click", () => {
            document.querySelectorAll(".nav-item").forEach(b => b.classList.remove("active"));
            btn.classList.add("active");
            document.querySelectorAll(".dash-section").forEach(sec => {
                sec.classList.toggle("hidden", sec.id !== "sec-" + btn.dataset.section);
            });
        });
    });

    let dash = null;
    let medicines = [];

    I18N.onLanguageChange(() => { if (dash) renderAll(); });

    async function loadAll() {
        try {
            const [d, meds] = await Promise.all([
                API.request("/api/nurse/dashboard"),
                API.request("/api/public/medicines")
            ]);
            dash = d;
            medicines = meds || [];
            renderAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    function renderAll() {
        const p = dash.profile;
        const assignments = dash.assignments || [];
        const alerts = dash.openAlerts || [];
        const mar = dash.marHistory || [];
        const notifs = dash.notifications || [];

        document.getElementById("nurse-topbar-sub").textContent = `${p.fullName} • ${p.nurseCode} (${p.wardAssigned})`;
        document.getElementById("kpi-nrs-code").textContent = p.nurseCode;
        document.getElementById("kpi-nrs-ward").textContent = p.wardAssigned;
        document.getElementById("kpi-nrs-patients").textContent = String(assignments.length);
        document.getElementById("kpi-nrs-alerts").textContent = String(alerts.length);
        document.getElementById("nrs-shift-sel").value = p.shiftStatus;

        document.getElementById("nurse-assignments-table").innerHTML = assignments.length
            ? `<table><thead><tr><th>Patient</th><th>Care Status</th><th>Care Schedule</th><th>Doctor Instructions</th></tr></thead><tbody>` +
              assignments.map(a => `<tr>
                  <td><strong>${API.esc(a.patient?.user?.fullName || "-")}</strong><br><small>${API.esc(a.patient?.patientUid || "")}</small></td>
                  <td><span class="badge ${a.patient?.careStatus === "CRITICAL" ? "badge-danger" : "badge-info"}">${API.esc(a.patient?.careStatus || "-")}</span></td>
                  <td>${API.esc(a.careSchedule)}</td>
                  <td>${API.esc(a.doctorInstructions || "-")}</td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No patients assigned yet. Hospital Admin can assign ward patients.</div>`;

        const patOpts = assignments.length
            ? assignments.map(a => `<option value="${a.patient.id}">${API.esc(a.patient.user.fullName)} (${API.esc(a.patient.patientUid)})</option>`).join("")
            : `<option value="">No assigned patients</option>`;
        ["nv-pat", "mar-pat", "nc-pat"].forEach(id => {
            document.getElementById(id).innerHTML = patOpts;
        });

        document.getElementById("mar-med").innerHTML = medicines.map(m =>
            `<option value="${m.id}">${API.esc(m.brandName)} (${API.esc(m.strength)})</option>`
        ).join("");

        document.getElementById("nurse-mar-table").innerHTML = mar.length
            ? `<table><thead><tr><th>MAR Code</th><th>Patient</th><th>Medicine</th><th>Dosage</th><th>Route</th><th>Status</th><th>Time</th></tr></thead><tbody>` +
              mar.map(m => `<tr>
                  <td><strong>${API.esc(m.marCode)}</strong></td>
                  <td>${API.esc(m.patient?.user?.fullName || "-")}</td>
                  <td>${API.esc(m.medicine?.brandName || "-")}</td>
                  <td>${API.esc(m.dosageGiven)}</td>
                  <td>${API.esc(m.route)}</td>
                  <td><span class="badge badge-success">${API.esc(m.status)}</span></td>
                  <td>${API.esc(API.formatDateTime(m.administeredAt))}</td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No medication administrations recorded yet.</div>`;

        const alertsEl = document.getElementById("nurse-open-alerts");
        alertsEl.innerHTML = alerts.length
            ? alerts.map(a => `<div class="alert ${a.severity === "CRITICAL" ? "alert-error" : "alert-warn"}" style="display:flex;justify-content:space-between;align-items:center;">
                  <div><strong>${API.esc(a.patient?.user?.fullName || "-")} – ${API.esc(a.parameterName)}: ${API.esc(a.observedValue)}</strong><div>${API.esc(a.message)}</div></div>
                  <button type="button" class="btn btn-outline btn-sm ack-btn" data-id="${a.id}">Acknowledge</button>
              </div>`).join("")
            : `<div class="alert alert-info" style="margin:0;">No open vital alerts.</div>`;
        alertsEl.querySelectorAll(".ack-btn").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    await API.request(`/api/monitoring/alerts/${btn.dataset.id}/acknowledge`, { method: "POST" });
                    API.showToast("Alert acknowledged.");
                    loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });

        const emEl = document.getElementById("nurse-emergency-cases");
        if (emEl) {
            const emCases = (dash.emergencyCases || []).filter(e => e.status !== "DISCHARGED");
            emEl.innerHTML = emCases.length
                ? `<table><thead><tr><th>Case</th><th>Patient</th><th>Severity</th><th>Doctor</th><th>Status</th></tr></thead><tbody>` +
                  emCases.map(e => `<tr>
                      <td><strong>${API.esc(e.caseCode)}</strong></td>
                      <td>${API.esc(e.patientName)} (${e.age}y)<br><small>${API.esc(e.symptoms)}</small></td>
                      <td><span class="badge ${e.severityLevel === "CRITICAL" ? "badge-danger" : "badge-warn"}">${API.esc(I18N.tEnum(e.severityLevel))}</span></td>
                      <td>${e.assignedDoctorName ? "Dr. " + API.esc(e.assignedDoctorName) : "Pending"}</td>
                      <td><span class="badge badge-neutral">${API.esc(API.formatToken(e.status))}</span></td>
                  </tr>`).join("") + `</tbody></table>`
                : `<div class="alert alert-info" style="margin:0;">No active hospital emergency cases.</div>`;
        }

        const notifEl = document.getElementById("nurse-notifications-list");
        notifEl.innerHTML = notifs.length
            ? notifs.map(n => `<div class="alert ${n.severity === "CRITICAL" ? "alert-error" : "alert-info"}" style="display:flex;justify-content:space-between;align-items:center;gap:1rem;">
                  <div><strong>${API.esc(n.title)}</strong><div>${API.esc(n.message)}</div><small>${API.esc(API.formatDateTime(n.createdAt))}</small></div>
                  ${n.read ? `<span class="badge badge-neutral">Read</span>` : `<button type="button" class="btn btn-outline btn-sm nurse-mark-read" data-id="${n.id}">Mark Read</button>`}
              </div>`).join("")
            : `<div class="alert alert-info" style="margin:0;">No notifications yet.</div>`;
        notifEl.querySelectorAll(".nurse-mark-read").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    await API.request(`/api/nurse/notifications/${btn.dataset.id}/read`, { method: "POST" });
                    loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    document.getElementById("nurse-shift-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            await API.request("/api/nurse/shift", {
                method: "PUT",
                body: JSON.stringify({ shiftStatus: document.getElementById("nrs-shift-sel").value })
            });
            API.showToast("Shift updated.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("nurse-vitals-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const pid = document.getElementById("nv-pat").value;
        if (!pid) return;
        try {
            await API.request("/api/nurse/vitals", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(pid),
                    heartRate: Number(document.getElementById("nv-hr").value),
                    systolicBp: Number(document.getElementById("nv-sbp").value),
                    diastolicBp: Number(document.getElementById("nv-dbp").value),
                    spo2: Number(document.getElementById("nv-spo2").value),
                    temperatureC: Number(document.getElementById("nv-temp").value),
                    notes: document.getElementById("nv-notes").value.trim()
                })
            });
            API.showToast("Vitals recorded.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("nurse-mar-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const pid = document.getElementById("mar-pat").value;
        if (!pid) return;
        try {
            await API.request("/api/nurse/mar", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(pid),
                    medicineId: Number(document.getElementById("mar-med").value),
                    dosageGiven: document.getElementById("mar-dose").value.trim(),
                    route: document.getElementById("mar-route").value,
                    status: document.getElementById("mar-status").value,
                    clinicalNotes: document.getElementById("mar-notes").value.trim()
                })
            });
            API.showToast("Medication administration logged.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("nurse-condition-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const pid = document.getElementById("nc-pat").value;
        if (!pid) return;
        try {
            await API.request(`/api/nurse/patients/${pid}/condition`, {
                method: "PUT",
                body: JSON.stringify({
                    careStatus: document.getElementById("nc-status").value,
                    notes: document.getElementById("nc-notes").value.trim()
                })
            });
            API.showToast("Patient condition updated.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    loadAll();
})();
