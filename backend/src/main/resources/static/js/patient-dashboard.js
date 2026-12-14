(function () {
    const I18N = window.DHMS_I18N;
    const API = window.DHMS_API;
    const session = API.requireRole(["ROLE_PATIENT"]);
    if (!session) return;

    I18N.mountLanguageSelector(document.getElementById("lang-switcher"));
    I18N.applyTranslations();

    let dashboardData = null;
    let publicDoctors = [];
    let monitoringData = { readings: [], alerts: [] };
    let labCatalog = [];
    let labReports = [];
    let accessHistory = [];
    let authMe = { mfaEnabled: false };

    document.getElementById("logout-btn").addEventListener("click", API.logout);
    document.getElementById("refresh-btn").addEventListener("click", loadAll);
    document.getElementById("print-invoice-btn").addEventListener("click", () => window.print());

    // Navigation
    document.querySelectorAll(".nav-item").forEach(btn => {
        btn.addEventListener("click", () => {
            document.querySelectorAll(".nav-item").forEach(b => b.classList.remove("active"));
            btn.classList.add("active");
            const target = btn.dataset.section;
            document.querySelectorAll(".dash-section").forEach(sec => {
                sec.classList.toggle("hidden", sec.id !== "sec-" + target);
            });
        });
    });

    I18N.onLanguageChange(() => {
        if (dashboardData) renderAll();
    });

    async function loadAll() {
        try {
            const [dash, docs, mon, catalog, myLabs, access, me] = await Promise.all([
                API.request("/api/patient/dashboard"),
                API.request("/api/public/doctors"),
                API.request("/api/monitoring/my"),
                API.request("/api/lab/catalog"),
                API.request("/api/lab/patient/my"),
                API.request("/api/patient/access-history"),
                API.request("/api/auth/me")
            ]);
            dashboardData = dash;
            publicDoctors = docs || [];
            monitoringData = mon || { readings: [], alerts: [] };
            labCatalog = catalog || [];
            labReports = myLabs || [];
            accessHistory = access || [];
            authMe = me || { mfaEnabled: false };
            renderAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    function renderAll() {
        const p = dashboardData.profile;
        const bills = dashboardData.bills || [];
        const payments = dashboardData.payments || [];
        const notifs = dashboardData.notifications || [];

        document.getElementById("patient-topbar-sub").textContent = `${p.fullName} • ${p.patientUid}`;
        document.getElementById("kpi-patient-uid").textContent = p.patientUid;
        document.getElementById("kpi-blood-group").textContent = p.bloodGroup;
        document.getElementById("kpi-care-status").textContent = I18N.tEnum(p.careStatus);

        const totalPaid = bills.reduce((s, b) => s + Number(b.paidAmount || 0), 0);
        const totalPending = bills.reduce((s, b) => s + Number(b.remainingAmount || 0), 0);
        document.getElementById("kpi-paid-amt").textContent = API.formatInr(totalPaid);
        document.getElementById("kpi-pending-amt").textContent = API.formatInr(totalPending);
        document.getElementById("kpi-unread-notifs").textContent = String(notifs.filter(n => !n.read).length);

        renderAssignedDoctor(p.assignedDoctor);
        renderBillingChart(bills);
        renderAppointments(dashboardData.appointments || []);
        renderProfile(p);
        populateDoctorSelects();
        renderMedicalHistory(dashboardData.medicalHistory || []);
        renderMonitoring();
        renderPrescriptions(dashboardData.prescriptions || []);
        renderLabSection();
        renderReports(dashboardData.reports || []);
        renderInvoices(bills);
        renderPayments(payments);
        renderConsents(dashboardData.consents || []);
        renderSecurityAndAccess();
        renderNotifications(notifs);
    }

    function renderAssignedDoctor(doc) {
        const el = document.getElementById("overview-assigned-doctor");
        if (!doc) {
            el.innerHTML = `<div class="alert alert-info">No primary doctor assigned yet. Book an appointment to connect with a specialist.</div>`;
            return;
        }
        el.innerHTML = `
            <div class="profile-meta-grid">
                <div class="meta-tile"><small>${API.esc(I18N.t("med.assigned.doctor"))}</small><strong>Dr. ${API.esc(doc.fullName)}</strong></div>
                <div class="meta-tile"><small>${API.esc(I18N.t("kpi.specialization"))}</small><strong>${API.esc(doc.specialization)}</strong></div>
                <div class="meta-tile"><small>${API.esc(I18N.t("field.department"))}</small><strong>${API.esc(doc.department)}</strong></div>
                <div class="meta-tile"><small>${API.esc(I18N.t("field.qualification"))}</small><strong>${API.esc(doc.qualification)}</strong></div>
            </div>`;
    }

    function renderBillingChart(bills) {
        const sum = (field) => bills.reduce((s, b) => s + Number(b[field] || 0), 0);
        window.DHMS_CHARTS.renderBarChart(document.getElementById("billing-chart"), [
            { label: I18N.t("bill.consultation"), value: sum("consultationFee"), displayValue: API.formatInr(sum("consultationFee")), color: "#0284c7" },
            { label: I18N.t("bill.tests"), value: sum("testCharges"), displayValue: API.formatInr(sum("testCharges")), color: "#0d9488" },
            { label: I18N.t("bill.medicines"), value: sum("medicineCharges"), displayValue: API.formatInr(sum("medicineCharges")), color: "#0ea5e9" },
            { label: I18N.t("bill.room"), value: sum("roomCharges"), displayValue: API.formatInr(sum("roomCharges")), color: "#14b8a6" },
            { label: I18N.t("bill.other"), value: sum("otherCharges"), displayValue: API.formatInr(sum("otherCharges")), color: "#64748b" }
        ], "No hospital bills issued yet.");
    }

    function renderAppointments(appts) {
        const html = appts.length === 0
            ? `<div class="alert alert-info" style="margin:0;">No appointments scheduled yet.</div>`
            : `<table><thead><tr><th>Code</th><th>Doctor</th><th>Department</th><th>Date & Time</th><th>Reason</th><th>Status</th></tr></thead><tbody>` +
              appts.map(a => `<tr>
                  <td><strong>${API.esc(a.appointmentCode)}</strong></td>
                  <td>Dr. ${API.esc(a.doctorName)}<br><small style="color:var(--text-muted);">${API.esc(a.specialization)}</small></td>
                  <td>${API.esc(a.department)}</td>
                  <td>${API.esc(API.formatDateTime(a.scheduledAt))}</td>
                  <td>${API.esc(a.reason)}</td>
                  <td><span class="badge badge-info">${API.esc(I18N.tEnum(a.status))}</span></td>
              </tr>`).join("") + `</tbody></table>`;
        document.getElementById("overview-appointments-table").innerHTML = html;
        document.getElementById("appointments-list").innerHTML = html;
    }

    function renderProfile(p) {
        document.getElementById("profile-meta").innerHTML = `
            <div class="meta-tile"><small>${API.esc(I18N.t("kpi.patient.id"))}</small><strong>${API.esc(p.patientUid)}</strong></div>
            <div class="meta-tile"><small>${API.esc(I18N.t("field.fullname"))}</small><strong>${API.esc(p.fullName)}</strong></div>
            <div class="meta-tile"><small>${API.esc(I18N.t("field.email"))}</small><strong>${API.esc(p.email)}</strong></div>
            <div class="meta-tile"><small>${API.esc(I18N.t("field.phone"))}</small><strong>${API.esc(p.phone)}</strong></div>
            <div class="meta-tile"><small>${API.esc(I18N.t("field.dob"))}</small><strong>${API.esc(p.dateOfBirth)}</strong></div>
            <div class="meta-tile"><small>${API.esc(I18N.t("field.blood"))}</small><strong>${API.esc(p.bloodGroup)}</strong></div>
            <div class="meta-tile"><small>${API.esc(I18N.t("field.allergies"))}</small><strong>${API.esc(p.allergies || "None reported")}</strong></div>
            <div class="meta-tile"><small>${API.esc(I18N.t("field.chronic"))}</small><strong>${API.esc(p.chronicConditions || "None reported")}</strong></div>`;
        document.getElementById("pf-ec-name").value = p.emergencyContactName || "";
        document.getElementById("pf-ec-phone").value = p.emergencyContactPhone || "";
        document.getElementById("pf-allergies").value = p.allergies || "";
        document.getElementById("pf-chronic").value = p.chronicConditions || "";
        document.getElementById("pf-address").value = p.address || "";
    }

    function populateDoctorSelects() {
        const opts = publicDoctors.map(d =>
            `<option value="${d.doctorId}">Dr. ${API.esc(d.fullName)} – ${API.esc(d.specialization)} (${API.formatInr(d.consultationFee)}) [${API.esc(I18N.tEnum(d.availabilityStatus))}]</option>`
        ).join("");
        const apptSel = document.getElementById("appt-doctor");
        const conSel = document.getElementById("consent-doctor");
        const labDocSel = document.getElementById("pat-lab-doc");
        apptSel.innerHTML = opts || `<option value="">No registered doctors available</option>`;
        conSel.innerHTML = opts || `<option value="">No registered doctors available</option>`;
        if (labDocSel) labDocSel.innerHTML = `<option value="">Assigned / Any Available Doctor</option>` + opts;

        const labTestSel = document.getElementById("pat-lab-test");
        if (labTestSel) {
            labTestSel.innerHTML = labCatalog.map(t =>
                `<option value="${t.id}">${API.esc(t.testName)} – ${API.esc(t.category)} (${API.formatInr(t.standardFee)})</option>`
            ).join("");
        }
    }

    function renderMedicalHistory(records) {
        const el = document.getElementById("medical-history-list");
        if (records.length === 0) {
            el.innerHTML = `<div class="alert alert-info">No consultation records recorded yet.</div>`;
            return;
        }
        el.innerHTML = records.map(r => `
            <div class="invoice-box" style="margin-bottom:0.9rem;">
                <div style="display:flex;justify-content:space-between;flex-wrap:wrap;gap:0.5rem;margin-bottom:0.5rem;">
                    <strong>${API.esc(r.recordCode)} • ${API.esc(API.formatDateTime(r.visitDate))}</strong>
                    <span class="badge ${r.clinicalAttentionRequired ? "badge-danger" : "badge-info"}">${API.esc(r.treatmentProgress)}</span>
                </div>
                <p style="margin:0.25rem 0;"><strong>Dr. ${API.esc(r.doctorName)}</strong> (${API.esc(r.department)})</p>
                <p style="margin:0.25rem 0;"><strong>${API.esc(I18N.t("med.diagnosis"))}:</strong> ${API.esc(r.diagnosis)}</p>
                <p style="margin:0.25rem 0;"><strong>${API.esc(I18N.t("med.treatment"))}:</strong> ${API.esc(r.treatmentPlan)}</p>
                ${r.vitalsSummary ? `<p style="margin:0.25rem 0;"><strong>${API.esc(I18N.t("med.vitals"))}:</strong> ${API.esc(r.vitalsSummary)}</p>` : ""}
            </div>`).join("");
    }

    function renderPrescriptions(list) {
        const el = document.getElementById("prescriptions-list");
        if (list.length === 0) {
            el.innerHTML = `<div class="alert alert-info">No prescriptions issued yet.</div>`;
            return;
        }
        el.innerHTML = list.map(rx => `
            <div class="invoice-box" style="margin-bottom:1rem;">
                <div style="display:flex;justify-content:space-between;flex-wrap:wrap;margin-bottom:0.5rem;">
                    <strong>${API.esc(rx.prescriptionCode)} – Dr. ${API.esc(rx.doctorName)} (${API.esc(rx.specialization)})</strong>
                    <span class="badge badge-success">${API.esc(rx.status)}</span>
                </div>
                <p style="margin:0 0 0.6rem;color:var(--text-secondary);">${API.esc(API.formatDateTime(rx.prescribedAt))} • ${API.esc(rx.instructions || "")}</p>
                <div class="table-wrap">
                    <table>
                        <thead><tr><th>${API.esc(I18N.t("med.medicine"))}</th><th>${API.esc(I18N.t("med.dosage"))}</th><th>${API.esc(I18N.t("med.frequency"))}</th><th>${API.esc(I18N.t("med.duration"))}</th><th>Qty</th><th>${API.esc(I18N.t("med.safety"))}</th></tr></thead>
                        <tbody>${rx.items.map(i => `
                            <tr>
                                <td><strong>${API.esc(i.brandName)}</strong><br><small>${API.esc(i.genericName)} (${API.esc(i.strength)})</small></td>
                                <td>${API.esc(i.dosage)}</td>
                                <td>${API.esc(i.frequency)}</td>
                                <td>${i.durationDays}</td>
                                <td>${i.quantity}</td>
                                <td><small style="color:var(--warn-text);">${API.esc(i.safetyWarnings || "-")}</small></td>
                            </tr>`).join("")}
                        </tbody>
                    </table>
                </div>
            </div>`).join("");
    }

    function renderReports(reports) {
        const el = document.getElementById("reports-list");
        if (reports.length === 0) {
            el.innerHTML = `<div class="alert alert-info" style="margin:0;">No diagnostic tests or medical reports recorded yet.</div>`;
            return;
        }
        el.innerHTML = `<table><thead><tr><th>Code</th><th>${API.esc(I18N.t("med.test.name"))}</th><th>${API.esc(I18N.t("med.test.category"))}</th><th>Doctor</th><th>Result</th><th>${API.esc(I18N.t("med.abnormality"))}</th><th>Status</th></tr></thead><tbody>` +
            reports.map(r => `<tr>
                <td><strong>${API.esc(r.reportCode)}</strong></td>
                <td>${API.esc(r.testName)}</td>
                <td>${API.esc(r.testCategory)}</td>
                <td>Dr. ${API.esc(r.doctorName)}</td>
                <td>${API.esc(r.resultSummary || r.recommendationNotes || "-")}</td>
                <td><span class="badge ${r.abnormalityFlag === "CRITICAL" ? "badge-danger" : r.abnormalityFlag === "ABNORMAL" ? "badge-warn" : "badge-neutral"}">${API.esc(I18N.tEnum(r.abnormalityFlag))}</span></td>
                <td>${API.esc(r.status)}</td>
            </tr>`).join("") + `</tbody></table>`;
    }

    function renderInvoices(bills) {
        const paySelect = document.getElementById("pay-invoice-select");
        const unpaid = bills.filter(b => Number(b.remainingAmount) > 0);
        paySelect.innerHTML = unpaid.length
            ? unpaid.map(b => `<option value="${b.id}">${API.esc(b.invoiceNumber)} – Remaining: ${API.formatInr(b.remainingAmount)}</option>`).join("")
            : `<option value="">All invoices paid</option>`;

        const el = document.getElementById("invoices-container");
        if (bills.length === 0) {
            el.innerHTML = `<div class="alert alert-info">No invoices issued yet.</div>`;
            return;
        }
        el.innerHTML = bills.map(b => `
            <div class="invoice-box" style="margin-bottom:1rem;">
                <div style="display:flex;justify-content:space-between;flex-wrap:wrap;gap:0.5rem;margin-bottom:0.75rem;">
                    <div>
                        <strong>${API.esc(b.invoiceNumber)}</strong>
                        <div style="font-size:0.8rem;color:var(--text-muted);">${API.esc(API.formatDateTime(b.issuedAt))}</div>
                    </div>
                    <span class="badge ${b.status === "PAID" ? "badge-success" : b.status === "PARTIALLY_PAID" ? "badge-warn" : "badge-danger"}">${API.esc(I18N.tEnum(b.status))}</span>
                </div>
                <div class="profile-meta-grid" style="margin-bottom:0.75rem;">
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.consultation"))}</small><strong>${API.formatInr(b.consultationFee)}</strong></div>
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.tests"))}</small><strong>${API.formatInr(b.testCharges)}</strong></div>
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.medicines"))}</small><strong>${API.formatInr(b.medicineCharges)}</strong></div>
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.room"))}</small><strong>${API.formatInr(b.roomCharges)}</strong></div>
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.other"))}</small><strong>${API.formatInr(b.otherCharges)}</strong></div>
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.total"))}</small><strong>${API.formatInr(b.totalAmount)}</strong></div>
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.paid"))}</small><strong>${API.formatInr(b.paidAmount)}</strong></div>
                    <div class="meta-tile"><small>${API.esc(I18N.t("bill.remaining"))}</small><strong>${API.formatInr(b.remainingAmount)}</strong></div>
                </div>
                <div class="table-wrap">
                    <table>
                        <thead><tr><th>Category</th><th>Description</th><th>Qty</th><th>Unit</th><th>Line Total</th></tr></thead>
                        <tbody>${b.items.map(i => `
                            <tr>
                                <td>${API.esc(i.category)}</td>
                                <td>${API.esc(i.description)}</td>
                                <td>${i.quantity}</td>
                                <td>${API.formatInr(i.unitAmount)}</td>
                                <td><strong>${API.formatInr(i.lineTotal)}</strong></td>
                            </tr>`).join("")}
                        </tbody>
                    </table>
                </div>
            </div>`).join("");
    }

    function renderPayments(payments) {
        const el = document.getElementById("payments-history-table");
        if (payments.length === 0) {
            el.innerHTML = `<div class="alert alert-info" style="margin:0;">No payments recorded yet.</div>`;
            return;
        }
        el.innerHTML = `<table><thead><tr><th>Receipt #</th><th>Invoice #</th><th>Amount</th><th>Method</th><th>Reference</th><th>Date</th></tr></thead><tbody>` +
            payments.map(p => `<tr>
                <td><strong>${API.esc(p.receiptNumber)}</strong></td>
                <td>${API.esc(p.invoiceNumber)}</td>
                <td><strong>${API.formatInr(p.amount)}</strong></td>
                <td>${API.esc(p.paymentMethod)}</td>
                <td>${API.esc(p.transactionReference || "-")}</td>
                <td>${API.esc(API.formatDateTime(p.paidAt))}</td>
            </tr>`).join("") + `</tbody></table>`;
    }

    function renderConsents(consents) {
        const el = document.getElementById("consents-table");
        if (consents.length === 0) {
            el.innerHTML = `<div class="alert alert-info" style="margin:0;">No doctor consent entries yet.</div>`;
            return;
        }
        el.innerHTML = `<table><thead><tr><th>Doctor</th><th>Specialization</th><th>Scope</th><th>Status</th><th>Updated</th></tr></thead><tbody>` +
            consents.map(c => `<tr>
                <td>Dr. ${API.esc(c.doctorName)}</td>
                <td>${API.esc(c.specialization)}</td>
                <td>${API.esc(c.scope)}</td>
                <td><span class="badge ${c.granted ? "badge-success" : "badge-danger"}">${c.granted ? "GRANTED" : "REVOKED"}</span></td>
                <td>${API.esc(API.formatDateTime(c.granted ? c.grantedAt : c.revokedAt))}</td>
            </tr>`).join("") + `</tbody></table>`;
    }

    function renderNotifications(notifs) {
        const el = document.getElementById("notifications-list");
        if (notifs.length === 0) {
            el.innerHTML = `<div class="alert alert-info">No notifications yet.</div>`;
            return;
        }
        el.innerHTML = notifs.map(n => `
            <div class="alert ${n.severity === "CRITICAL" ? "alert-error" : n.severity === "WARNING" ? "alert-warn" : "alert-info"}" style="display:flex;justify-content:space-between;align-items:center;gap:1rem;">
                <div>
                    <strong>${API.esc(n.title)}</strong> <span class="badge badge-neutral">${API.esc(n.deliveryChannel || "IN_APP")} • ${API.esc(n.deliveryStatus || "DELIVERED")}</span>
                    <div>${API.esc(n.message)}</div>
                    <small>${API.esc(API.formatDateTime(n.createdAt))}</small>
                </div>
                ${n.read ? `<span class="badge badge-neutral">Read</span>` : `<button type="button" class="btn btn-outline btn-sm mark-read-btn" data-id="${n.id}">Mark Read</button>`}
            </div>`).join("");

        el.querySelectorAll(".mark-read-btn").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    await API.request(`/api/patient/notifications/${btn.dataset.id}/read`, { method: "POST" });
                    await loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    function renderMonitoring() {
        const readings = monitoringData.readings || [];
        const alerts = monitoringData.alerts || [];
        window.DHMS_CHARTS.renderTrendLineChart(document.getElementById("patient-vitals-chart"), readings, "No vital readings recorded by clinical staff or wearable devices yet.");

        document.getElementById("patient-readings-table").innerHTML = readings.length
            ? `<table><thead><tr><th>Time</th><th>Source</th><th>HR</th><th>BP</th><th>SpO2</th><th>Temp</th><th>Flag</th></tr></thead><tbody>` +
              readings.map(r => `<tr>
                  <td>${API.esc(API.formatDateTime(r.recordedAt))}</td>
                  <td><small>${API.esc(r.sourceType)}</small></td>
                  <td>${r.heartRate} bpm</td>
                  <td>${r.systolicBp}/${r.diastolicBp}</td>
                  <td>${r.spo2}%</td>
                  <td>${r.temperatureC} °C</td>
                  <td><span class="badge ${r.critical ? "badge-danger" : "badge-success"}">${r.critical ? "CRITICAL" : "NORMAL"}</span></td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No health readings recorded yet.</div>`;

        document.getElementById("patient-monitoring-alerts").innerHTML = alerts.length
            ? alerts.map(a => `<div class="alert ${a.severity === "CRITICAL" ? "alert-error" : "alert-warn"}">
                  <strong>${API.esc(a.parameterName)}: ${API.esc(a.observedValue)}</strong>
                  <div>${API.esc(a.message)}</div>
                  <small>${API.esc(API.formatDateTime(a.createdAt))} • ${a.acknowledged ? "Acknowledged" : "Pending Clinical Review"}</small>
              </div>`).join("")
            : `<div class="alert alert-info" style="margin:0;">No threshold alerts triggered.</div>`;
    }

    function renderLabSection() {
        const el = document.getElementById("patient-lab-reports-list");
        if (!el) return;
        if (labReports.length === 0) {
            el.innerHTML = `<div class="alert alert-info" style="margin:0;">No laboratory bookings yet.</div>`;
            return;
        }
        el.innerHTML = `<table><thead><tr><th>Code</th><th>Test</th><th>Barcode</th><th>Status</th><th>Result / Flag</th><th>Attachment</th></tr></thead><tbody>` +
            labReports.map(lr => `<tr>
                <td><strong>${API.esc(lr.labReportCode)}</strong></td>
                <td>${API.esc(lr.labTest?.testName || "-")}</td>
                <td><code>${API.esc(lr.sampleBarcode || "-")}</code></td>
                <td><span class="badge badge-info">${API.esc(lr.status)}</span></td>
                <td>${API.esc(lr.resultSummary || "-")} <span class="badge ${lr.abnormalityFlag === "CRITICAL" ? "badge-danger" : "badge-neutral"}">${API.esc(lr.abnormalityFlag)}</span></td>
                <td>${lr.documentFilename ? `<button type="button" class="btn btn-outline btn-sm download-lab-doc" data-id="${lr.id}" data-name="${API.esc(lr.documentFilename)}">Download</button>` : "-"}</td>
            </tr>`).join("") + `</tbody></table>`;

        el.querySelectorAll(".download-lab-doc").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    const resp = await fetch(`/api/lab/reports/${btn.dataset.id}/document`, {
                        headers: { "Authorization": "Bearer " + API.getSession().token }
                    });
                    if (!resp.ok) throw new Error("Unable to download document");
                    const blob = await resp.blob();
                    const url = URL.createObjectURL(blob);
                    const a = document.createElement("a");
                    a.href = url;
                    a.download = btn.dataset.name || "lab-report";
                    a.click();
                    URL.revokeObjectURL(url);
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    function renderSecurityAndAccess() {
        const mfaBox = document.getElementById("pat-mfa-box");
        if (mfaBox) {
            mfaBox.innerHTML = authMe.mfaEnabled
                ? `<div class="alert alert-success">TOTP Multi-Factor Authentication is <strong>ENABLED</strong>.</div>
                   <form id="pat-mfa-disable-form" style="display:flex;gap:0.5rem;">
                       <input id="pat-mfa-dis-code" type="text" pattern="\\d{6}" maxlength="6" placeholder="6-digit TOTP code" required>
                       <button type="submit" class="btn btn-danger btn-sm">Disable MFA</button>
                   </form>`
                : `<div class="alert alert-info">Protect your health records with TOTP Authenticator MFA.</div>
                   <button type="button" id="pat-mfa-setup-btn" class="btn btn-primary btn-sm">Setup TOTP MFA</button>
                   <div id="pat-mfa-setup-area" class="hidden" style="margin-top:0.75rem;"></div>`;

            const setupBtn = document.getElementById("pat-mfa-setup-btn");
            if (setupBtn) {
                setupBtn.addEventListener("click", async () => {
                    try {
                        const s = await API.request("/api/auth/mfa/setup", { method: "POST" });
                        const area = document.getElementById("pat-mfa-setup-area");
                        area.classList.remove("hidden");
                        area.innerHTML = `
                            ${s.qrDataUri ? `<div style="margin-bottom:0.65rem;"><img src="${API.esc(s.qrDataUri)}" alt="TOTP MFA QR Code" width="168" height="168" style="border:1px solid #cbd5e1;border-radius:8px;padding:4px;background:#ffffff;"></div>` : ""}
                            <p style="font-size:0.82rem;word-break:break-all;margin:0 0 0.5rem;"><strong>Manual Setup Key:</strong> <code>${API.esc(s.secret)}</code></p>
                            <form id="pat-mfa-enable-form" style="display:flex;gap:0.5rem;">
                                <input id="pat-mfa-en-code" type="text" pattern="\\d{6}" maxlength="6" placeholder="Enter 6-digit code" required>
                                <button type="submit" class="btn btn-teal btn-sm">Verify & Enable</button>
                            </form>`;
                        document.getElementById("pat-mfa-enable-form").addEventListener("submit", async (ev) => {
                            ev.preventDefault();
                            try {
                                await API.request("/api/auth/mfa/enable", {
                                    method: "POST",
                                    body: JSON.stringify({ totpCode: document.getElementById("pat-mfa-en-code").value.trim() })
                                });
                                API.showToast("MFA enabled.");
                                loadAll();
                            } catch (err) {
                                API.showToast(err.message, true);
                            }
                        });
                    } catch (err) {
                        API.showToast(err.message, true);
                    }
                });
            }
            const disForm = document.getElementById("pat-mfa-disable-form");
            if (disForm) {
                disForm.addEventListener("submit", async (ev) => {
                    ev.preventDefault();
                    try {
                        await API.request("/api/auth/mfa/disable", {
                            method: "POST",
                            body: JSON.stringify({ totpCode: document.getElementById("pat-mfa-dis-code").value.trim() })
                        });
                        API.showToast("MFA disabled.");
                        loadAll();
                    } catch (err) {
                        API.showToast(err.message, true);
                    }
                });
            }
        }

        const accEl = document.getElementById("pat-access-history");
        if (accEl) {
            accEl.innerHTML = accessHistory.length
                ? `<table><thead><tr><th>Time</th><th>Actor Role</th><th>Action</th><th>Details</th></tr></thead><tbody>` +
                  accessHistory.slice(0, 20).map(a => `<tr>
                      <td>${API.esc(API.formatDateTime(a.createdAt))}</td>
                      <td>${API.esc(a.actorRole)}</td>
                      <td><strong>${API.esc(a.action)}</strong></td>
                      <td>${API.esc(a.details)}</td>
                  </tr>`).join("") + `</tbody></table>`
                : `<div class="alert alert-info" style="margin:0;">No access logs recorded yet.</div>`;
        }
    }

    // Form Handlers
    document.getElementById("patient-profile-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            await API.request("/api/patient/profile", {
                method: "PUT",
                body: JSON.stringify({
                    address: document.getElementById("pf-address").value.trim(),
                    emergencyContactName: document.getElementById("pf-ec-name").value.trim(),
                    emergencyContactPhone: document.getElementById("pf-ec-phone").value.trim(),
                    allergies: document.getElementById("pf-allergies").value.trim(),
                    chronicConditions: document.getElementById("pf-chronic").value.trim()
                })
            });
            API.showToast("Profile updated.");
            await loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("book-appointment-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const doctorId = document.getElementById("appt-doctor").value;
        const dtVal = document.getElementById("appt-datetime").value;
        if (!doctorId || !dtVal) {
            API.showToast("Select a doctor and future date/time.", true);
            return;
        }
        try {
            await API.request("/api/patient/appointments", {
                method: "POST",
                body: JSON.stringify({
                    doctorId: Number(doctorId),
                    scheduledAt: new Date(dtVal).toISOString(),
                    reason: document.getElementById("appt-reason").value.trim(),
                    priorityLevel: document.getElementById("appt-priority").value
                })
            });
            document.getElementById("appt-reason").value = "";
            API.showToast("Appointment booked and consultation invoice issued.");
            await loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("patient-pay-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const billingId = document.getElementById("pay-invoice-select").value;
        if (!billingId) {
            API.showToast("No pending invoice selected.", true);
            return;
        }
        try {
            await API.request("/api/billing/patient/pay", {
                method: "POST",
                body: JSON.stringify({
                    billingId: Number(billingId),
                    amount: Number(document.getElementById("pay-amount").value),
                    paymentMethod: document.getElementById("pay-method").value,
                    transactionReference: document.getElementById("pay-ref").value.trim()
                })
            });
            document.getElementById("pay-amount").value = "";
            document.getElementById("pay-ref").value = "";
            API.showToast("Payment recorded and receipt generated.");
            await loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("consent-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const doctorId = document.getElementById("consent-doctor").value;
        if (!doctorId) return;
        try {
            await API.request("/api/patient/consents", {
                method: "POST",
                body: JSON.stringify({
                    doctorId: Number(doctorId),
                    granted: document.getElementById("consent-action").value === "true",
                    notes: document.getElementById("consent-notes").value.trim()
                })
            });
            API.showToast("Consent preference updated.");
            await loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    const patBookLabForm = document.getElementById("patient-book-lab-form");
    if (patBookLabForm) {
        patBookLabForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            const testId = document.getElementById("pat-lab-test").value;
            const docId = document.getElementById("pat-lab-doc").value;
            if (!testId || !dashboardData?.profile?.patientId) return;
            try {
                await API.request("/api/lab/reports", {
                    method: "POST",
                    body: JSON.stringify({
                        patientId: dashboardData.profile.patientId,
                        labTestId: Number(testId),
                        doctorId: docId ? Number(docId) : null
                    })
                });
                API.showToast("Laboratory test booked and billed.");
                await loadAll();
            } catch (err) {
                API.showToast(err.message, true);
            }
        });
    }

    loadAll();
})();
