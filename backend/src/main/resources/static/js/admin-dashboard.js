(function () {
    const I18N = window.DHMS_I18N;
    const API = window.DHMS_API;
    const session = API.requireRole(["ROLE_ADMIN"]);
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

    let analytics = null, bedsData = null, labReports = [], pharmacyData = null, medicines = [], integrations = [];

    const expInput = document.getElementById("pr-exp");
    if (expInput) {
        expInput.min = new Date(Date.now() + 86400000).toISOString().split("T")[0];
    }

    I18N.onLanguageChange(() => { if (analytics) renderAll(); });

    async function loadAll() {
        try {
            const [an, bd, lr, ph, meds, integ] = await Promise.all([
                API.request("/api/admin/analytics"),
                API.request("/api/beds"),
                API.request("/api/lab/reports"),
                API.request("/api/pharmacy/overview"),
                API.request("/api/public/medicines"),
                API.request("/api/integrations/status")
            ]);
            analytics = an;
            bedsData = bd;
            labReports = lr || [];
            pharmacyData = ph;
            medicines = meds || [];
            integrations = integ || [];
            renderAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    function renderAll() {
        document.getElementById("admin-topbar-sub").textContent = `${session.fullName} • ${session.identifier}`;
        document.getElementById("adm-kpi-admdis").textContent = `${analytics.totalAdmissions} / ${analytics.totalDischarges}`;
        document.getElementById("adm-kpi-beds").textContent = `${analytics.beds.occupancyPercent}% (${analytics.beds.occupied}/${analytics.beds.total})`;
        document.getElementById("adm-kpi-docs").textContent = `${analytics.doctors.available} / ${analytics.doctors.total}`;
        document.getElementById("adm-kpi-emg").textContent = String(analytics.emergencies.active);
        document.getElementById("adm-kpi-rev").textContent = API.formatInr(analytics.finance.revenueCollected);
        document.getElementById("adm-kpi-out").textContent = API.formatInr(analytics.finance.outstandingPayments);

        window.DHMS_CHARTS.renderBarChart(document.getElementById("adm-ops-chart"), [
            { label: "Total Patients", value: analytics.totalPatients, color: "#0284c7" },
            { label: "Appointments", value: analytics.appointments.total, color: "#0ea5e9" },
            { label: "Lab Requests", value: analytics.laboratory.totalRequests, color: "#0d9488" },
            { label: "Emergency Cases", value: analytics.emergencies.total, color: "#dc2626" },
            { label: "Low-Stock Batches", value: analytics.pharmacy.lowStockCount, color: "#d97706" }
        ], "Hospital data will appear once clinical activity begins.");

        window.DHMS_CHARTS.renderBarChart(document.getElementById("adm-fin-chart"), [
            { label: "Total Billed", value: Number(analytics.finance.totalBilled), displayValue: API.formatInr(analytics.finance.totalBilled), color: "#0284c7" },
            { label: "Revenue Collected", value: Number(analytics.finance.revenueCollected), displayValue: API.formatInr(analytics.finance.revenueCollected), color: "#0d9488" },
            { label: "Outstanding Balance", value: Number(analytics.finance.outstandingPayments), displayValue: API.formatInr(analytics.finance.outstandingPayments), color: "#d97706" }
        ], "No hospital invoices recorded yet.");

        renderBeds();
        renderLab();
        renderPharmacy();
        renderNurses();
        renderSecurity();
    }

    function renderBeds() {
        document.getElementById("adm-bed-kpis").innerHTML = `
            <div class="kpi-card"><div class="kpi-label">Total Beds</div><p class="kpi-value">${bedsData.totalBeds}</p></div>
            <div class="kpi-card"><div class="kpi-label">ICU Available</div><p class="kpi-value">${bedsData.icuAvailable}/${bedsData.icuTotal}</p></div>
            <div class="kpi-card"><div class="kpi-label">Emergency Available</div><p class="kpi-value">${bedsData.emergencyAvailable}/${bedsData.emergencyTotal}</p></div>
            <div class="kpi-card"><div class="kpi-label">General Ward Available</div><p class="kpi-value">${bedsData.generalAvailable}/${bedsData.generalTotal}</p></div>`;

        const pats = analytics.patientsList || [];
        document.getElementById("ab-pat").innerHTML = pats.length
            ? pats.map(p => `<option value="${p.id}">${API.esc(p.user?.fullName || "-")} (${API.esc(p.patientUid)})</option>`).join("")
            : `<option value="">No patients</option>`;

        const availBeds = (bedsData.beds || []).filter(b => b.status === "AVAILABLE");
        document.getElementById("ab-bed").innerHTML = availBeds.length
            ? availBeds.map(b => `<option value="${b.id}">${API.esc(b.bedCode)} – ${API.esc(b.wardName)} (${API.formatInr(b.dailyRate)}/d)</option>`).join("")
            : `<option value="">No available beds</option>`;

        document.getElementById("adm-beds-grid").innerHTML = `<table><thead><tr><th>Bed</th><th>Ward</th><th>Rate</th><th>Status</th><th>Patient</th></tr></thead><tbody>` +
            (bedsData.beds || []).map(b => `<tr>
                <td><strong>${API.esc(b.bedCode)}</strong></td>
                <td>${API.esc(b.wardType)}</td>
                <td>${API.formatInr(b.dailyRate)}</td>
                <td><span class="badge ${b.status === "AVAILABLE" ? "badge-success" : "badge-danger"}">${API.esc(b.status)}</span></td>
                <td>${API.esc(b.currentPatient?.user?.fullName || "-")}</td>
            </tr>`).join("") + `</tbody></table>`;

        const adms = bedsData.activeAdmissions || [];
        document.getElementById("adm-admissions-table").innerHTML = adms.length
            ? `<table><thead><tr><th>Code</th><th>Patient</th><th>Bed</th><th>Status</th><th>Action</th></tr></thead><tbody>` +
              adms.map(a => `<tr>
                  <td><strong>${API.esc(a.admissionCode)}</strong></td>
                  <td>${API.esc(a.patient?.user?.fullName || "-")}</td>
                  <td>${API.esc(a.bed?.bedCode || "-")}</td>
                  <td><span class="badge ${a.status === "ADMITTED" ? "badge-warn" : "badge-neutral"}">${API.esc(a.status)}</span></td>
                  <td>${a.status === "ADMITTED" ? `<button type="button" class="btn btn-outline btn-sm adm-discharge-btn" data-id="${a.id}">Discharge</button>` : "-"}</td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No admissions recorded.</div>`;

        document.querySelectorAll(".adm-discharge-btn").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    await API.request(`/api/beds/admissions/${btn.dataset.id}/discharge`, {
                        method: "POST",
                        body: JSON.stringify({ dischargeSummary: "Discharged from hospital administration desk." })
                    });
                    API.showToast("Discharged & room billing generated.");
                    loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    function renderLab() {
        const uploadable = labReports.filter(lr => lr.status !== "DOCTOR_REVIEWED");
        document.getElementById("lu-report").innerHTML = uploadable.length
            ? uploadable.map(lr => `<option value="${lr.id}">${API.esc(lr.labReportCode)} – ${API.esc(lr.labTest?.testName || "-")} (${API.esc(API.formatToken(lr.status))})</option>`).join("")
            : `<option value="">No pending lab requests</option>`;

        document.getElementById("adm-lab-table").innerHTML = labReports.length
            ? `<table><thead><tr><th>Code</th><th>Patient</th><th>Test</th><th>Barcode</th><th>Status</th><th>Advance</th></tr></thead><tbody>` +
              labReports.map(lr => `<tr>
                  <td><strong>${API.esc(lr.labReportCode)}</strong></td>
                  <td>${API.esc(lr.patient?.user?.fullName || "-")}</td>
                  <td>${API.esc(lr.labTest?.testName || "-")}</td>
                  <td><code>${API.esc(lr.sampleBarcode || "-")}</code></td>
                  <td><span class="badge badge-info">${API.esc(API.formatToken(lr.status))}</span></td>
                  <td>${lr.status === "REQUESTED" ? `<button type="button" class="btn btn-outline btn-sm collect-lab-btn" data-id="${lr.id}">Collect Sample</button>` : API.esc(API.formatToken(lr.abnormalityFlag))}</td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No lab requests yet.</div>`;

        document.querySelectorAll(".collect-lab-btn").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    await API.request(`/api/lab/reports/${btn.dataset.id}/status`, {
                        method: "PUT",
                        body: JSON.stringify({ status: "SAMPLE_COLLECTED" })
                    });
                    API.showToast("Sample collected.");
                    loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    function renderPharmacy() {
        document.getElementById("pr-med").innerHTML = medicines.map(m =>
            `<option value="${m.id}">${API.esc(m.brandName)} (${API.esc(m.strength)})</option>`
        ).join("");

        const inv = pharmacyData.inventory || [];
        document.getElementById("adm-inv-table").innerHTML = `<table><thead><tr><th>Batch</th><th>Medicine</th><th>Stock</th><th>Expiry</th><th>Status</th></tr></thead><tbody>` +
            inv.map(i => {
                const low = i.stockQuantity <= i.reorderLevel;
                return `<tr>
                    <td><code>${API.esc(i.batchNumber)}</code></td>
                    <td>${API.esc(i.medicine?.brandName || "-")}</td>
                    <td><strong>${i.stockQuantity}</strong></td>
                    <td>${API.esc(i.expiryDate)}</td>
                    <td><span class="badge ${low ? "badge-danger" : "badge-success"}">${low ? "LOW STOCK" : "OK"}</span></td>
                </tr>`;
            }).join("") + `</tbody></table>`;

        const pending = (pharmacyData.pendingPrescriptions || []).filter(rx => rx.status === "ACTIVE");
        document.getElementById("adm-rx-table").innerHTML = pending.length
            ? `<table><thead><tr><th>Rx</th><th>Patient</th><th>Items</th><th>Action</th></tr></thead><tbody>` +
              pending.map(rx => `<tr>
                  <td><strong>${API.esc(rx.prescriptionCode)}</strong></td>
                  <td>${API.esc(rx.patient?.user?.fullName || "-")}</td>
                  <td>${rx.items.length}</td>
                  <td><button type="button" class="btn btn-primary btn-sm adm-disp-btn" data-id="${rx.id}">Dispense</button></td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No pending prescriptions.</div>`;

        document.querySelectorAll(".adm-disp-btn").forEach(btn => {
            btn.addEventListener("click", async () => {
                btn.disabled = true;
                try {
                    await API.request("/api/pharmacy/dispense", {
                        method: "POST",
                        body: JSON.stringify({ prescriptionId: Number(btn.dataset.id) })
                    });
                    API.showToast("Dispensed & billed.");
                    await loadAll();
                } catch (err) {
                    btn.disabled = false;
                    API.showToast(err.message, true);
                }
            });
        });
    }

    function renderNurses() {
        const nurses = analytics.nursesList || [];
        const pats = analytics.patientsList || [];
        document.getElementById("na-nurse").innerHTML = nurses.length
            ? nurses.map(n => `<option value="${n.id}">${API.esc(n.user?.fullName || "-")} (${API.esc(n.nurseCode)} – ${API.esc(n.wardAssigned)})</option>`).join("")
            : `<option value="">No registered nurses</option>`;
        document.getElementById("na-pat").innerHTML = pats.length
            ? pats.map(p => `<option value="${p.id}">${API.esc(p.user?.fullName || "-")} (${API.esc(p.patientUid)})</option>`).join("")
            : `<option value="">No patients</option>`;

        document.getElementById("adm-nurses-table").innerHTML = nurses.length
            ? `<table><thead><tr><th>Code</th><th>Name</th><th>Department</th><th>Ward</th><th>Shift</th></tr></thead><tbody>` +
              nurses.map(n => `<tr>
                  <td><strong>${API.esc(n.nurseCode)}</strong></td>
                  <td>${API.esc(n.user?.fullName || "-")}</td>
                  <td>${API.esc(n.department)}</td>
                  <td>${API.esc(n.wardAssigned)}</td>
                  <td><span class="badge badge-info">${API.esc(n.shiftStatus)}</span></td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No nurses registered yet.</div>`;
    }

    function renderSecurity() {
        document.getElementById("adm-integrations-table").innerHTML = `<table><thead><tr><th>Integration</th><th>Status</th><th>Missing Env / Notes</th></tr></thead><tbody>` +
            integrations.map(i => `<tr>
                <td><strong>${API.esc(i.name)}</strong></td>
                <td><span class="badge ${i.configured ? "badge-success" : "badge-warn"}">${API.esc(i.status)}</span></td>
                <td>${i.missingCredentials?.length ? `<code>${API.esc(i.missingCredentials.join(", "))}</code><br>` : ""}${API.esc(i.details)}</td>
            </tr>`).join("") + `</tbody></table>`;

        const evs = analytics.securityEvents || [];
        document.getElementById("adm-security-events").innerHTML = evs.length
            ? `<table><thead><tr><th>Time</th><th>Email</th><th>Event</th><th>Risk</th><th>IP</th></tr></thead><tbody>` +
              evs.slice(0, 20).map(e => `<tr>
                  <td>${API.esc(API.formatDateTime(e.createdAt))}</td>
                  <td>${API.esc(e.email)}</td>
                  <td>${API.esc(e.eventType)}</td>
                  <td><span class="badge ${e.riskLevel === "CRITICAL" || e.riskLevel === "HIGH" ? "badge-danger" : "badge-neutral"}">${API.esc(e.riskLevel)}</span></td>
                  <td>${API.esc(e.ipAddress || "-")}</td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No security events yet.</div>`;

        const logs = analytics.recentAuditLogs || [];
        document.getElementById("adm-audit-logs").innerHTML = logs.length
            ? `<table><thead><tr><th>Time</th><th>Role</th><th>Action</th><th>Details</th></tr></thead><tbody>` +
              logs.slice(0, 20).map(l => `<tr>
                  <td>${API.esc(API.formatDateTime(l.createdAt))}</td>
                  <td>${API.esc(l.actorRole)}</td>
                  <td><strong>${API.esc(l.action)}</strong></td>
                  <td>${API.esc(l.details)}</td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No audit logs yet.</div>`;
    }

    document.getElementById("adm-admit-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const pid = document.getElementById("ab-pat").value;
        const bid = document.getElementById("ab-bed").value;
        if (!pid || !bid) {
            API.showToast("Select both a patient and an available bed.", true);
            return;
        }
        try {
            await API.request("/api/beds/admit", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(pid),
                    bedId: Number(bid),
                    admissionType: document.getElementById("ab-type").value,
                    reason: document.getElementById("ab-reason").value.trim()
                })
            });
            API.showToast("Patient admitted.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("adm-lab-upload-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const id = document.getElementById("lu-report").value;
        if (!id) return;
        const fd = new FormData();
        fd.append("resultSummary", document.getElementById("lu-summary").value.trim());
        fd.append("abnormalityFlag", document.getElementById("lu-flag").value);
        const f = document.getElementById("lu-file").files[0];
        if (f) fd.append("file", f);
        try {
            await API.requestMultipart(`/api/lab/reports/${id}/upload`, fd);
            e.target.reset();
            API.showToast("Lab report uploaded.");
            await loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("adm-restock-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            await API.request("/api/pharmacy/restock", {
                method: "POST",
                body: JSON.stringify({
                    medicineId: Number(document.getElementById("pr-med").value),
                    category: document.getElementById("pr-cat").value.trim(),
                    batchNumber: document.getElementById("pr-batch").value.trim(),
                    quantity: Number(document.getElementById("pr-qty").value),
                    reorderLevel: Number(document.getElementById("pr-reorder").value),
                    expiryDate: document.getElementById("pr-exp").value,
                    supplierName: document.getElementById("pr-sup").value.trim()
                })
            });
            API.showToast("Inventory batch restocked.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("adm-nurse-assign-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            await API.request("/api/admin/nurse-assignments", {
                method: "POST",
                body: JSON.stringify({
                    nurseId: Number(document.getElementById("na-nurse").value),
                    patientId: Number(document.getElementById("na-pat").value),
                    careSchedule: document.getElementById("na-sched").value.trim(),
                    doctorInstructions: document.getElementById("na-inst").value.trim()
                })
            });
            API.showToast("Nurse assigned to patient.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    loadAll();
})();
