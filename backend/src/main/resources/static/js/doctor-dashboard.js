(function () {
    const I18N = window.DHMS_I18N;
    const API = window.DHMS_API;
    const session = API.requireRole(["ROLE_DOCTOR"]);
    if (!session) return;

    I18N.mountLanguageSelector(document.getElementById("lang-switcher"));
    I18N.applyTranslations();

    let dash = null;
    let medicines = [];
    let invoices = [];
    let auditLogs = [];
    let integrations = [];
    let openAlerts = [];
    let bedsData = { beds: [], activeAdmissions: [] };
    let labCatalog = [];
    let labReports = [];
    let pharmacyData = { pendingPrescriptions: [] };
    let selectedAiPatientId = null;
    let aiRecords = [];

    document.getElementById("logout-btn").addEventListener("click", API.logout);
    document.getElementById("refresh-btn").addEventListener("click", loadAll);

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
        if (dash) renderAll();
    });

    async function loadAll() {
        try {
            const [d, meds, inv, logs, integ, alerts, beds, lCat, lRep, pharm] = await Promise.all([
                API.request("/api/doctor/dashboard"),
                API.request("/api/public/medicines"),
                API.request("/api/billing/hospital/invoices"),
                API.request("/api/billing/hospital/audit-logs"),
                API.request("/api/integrations/status"),
                API.request("/api/monitoring/alerts"),
                API.request("/api/beds"),
                API.request("/api/lab/catalog"),
                API.request("/api/lab/reports"),
                API.request("/api/pharmacy/overview")
            ]);
            dash = d;
            medicines = meds || [];
            invoices = inv || [];
            auditLogs = logs || [];
            integrations = integ || [];
            openAlerts = alerts || [];
            bedsData = beds || { beds: [], activeAdmissions: [] };
            labCatalog = lCat || [];
            labReports = lRep || [];
            pharmacyData = pharm || { pendingPrescriptions: [] };
            if ((dash.patients || []).length > 0) {
                const targetAiPid = selectedAiPatientId && dash.patients.some(p => String(p.patientId) === String(selectedAiPatientId))
                    ? selectedAiPatientId
                    : dash.patients[0].patientId;
                selectedAiPatientId = String(targetAiPid);
                aiRecords = await API.request(`/api/ai/patient/${targetAiPid}`).catch(() => []);
            } else {
                aiRecords = [];
            }
            renderAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    function renderAll() {
        const doc = dash.profile;
        const patients = dash.patients || [];
        const schedule = dash.schedule || [];
        const emergencies = dash.emergencyCases || [];
        const notifs = dash.notifications || [];

        document.getElementById("doctor-topbar-sub").textContent =
            `Dr. ${doc.fullName} • ${doc.specialization} (${doc.doctorCode})`;

        document.getElementById("kpi-doc-code").textContent = doc.doctorCode;
        document.getElementById("kpi-doc-spec").textContent = doc.specialization;
        document.getElementById("kpi-doc-patients").textContent = String(patients.length);
        document.getElementById("kpi-doc-attention").textContent = String(patients.filter(p => p.attentionRequired).length);
        document.getElementById("kpi-doc-emergencies").textContent = String(
            emergencies.filter(e => e.status !== "DISCHARGED").length
        );

        document.getElementById("doc-status-sel").value = doc.availabilityStatus;
        document.getElementById("doc-em-duty").checked = !!doc.emergencyDuty;

        renderAcuityChart(patients);
        renderPatientsTables(patients);
        renderSchedule(schedule);
        populatePatientAndMedicineSelects(patients);
        renderMonitoringAlerts();
        renderAiRecords();
        renderOperations();
        renderBillingAndAudits();
        renderIntegrations();
        renderNotifications(notifs);
    }

    function renderAcuityChart(patients) {
        const countBy = (st) => patients.filter(p => p.careStatus === st).length;
        window.DHMS_CHARTS.renderBarChart(document.getElementById("doctor-acuity-chart"), [
            { label: I18N.tEnum("CRITICAL"), value: countBy("CRITICAL"), color: "#dc2626" },
            { label: I18N.tEnum("OBSERVATION"), value: countBy("OBSERVATION"), color: "#d97706" },
            { label: I18N.tEnum("STABLE"), value: countBy("STABLE"), color: "#0d9488" },
            { label: I18N.tEnum("DISCHARGED"), value: countBy("DISCHARGED"), color: "#64748b" }
        ], "No authorized patients assigned yet.");
    }

    function renderPatientsTables(patients) {
        const attentionList = patients.filter(p => p.attentionRequired);
        const buildTable = (rows, emptyMsg) => {
            if (rows.length === 0) return `<div class="alert alert-info" style="margin:0;">${emptyMsg}</div>`;
            return `<table><thead><tr><th>Patient ID</th><th>Name</th><th>Blood</th><th>Status</th><th>Attention</th><th>Action</th></tr></thead><tbody>` +
                rows.map(p => `<tr>
                    <td><strong>${API.esc(p.patientUid)}</strong></td>
                    <td>${API.esc(p.fullName)}</td>
                    <td>${API.esc(p.bloodGroup)}</td>
                    <td><span class="badge ${p.careStatus === "CRITICAL" ? "badge-danger" : p.careStatus === "OBSERVATION" ? "badge-warn" : "badge-success"}">${API.esc(I18N.tEnum(p.careStatus))}</span></td>
                    <td>${p.attentionRequired ? `<span class="badge badge-danger">ATTENTION REQUIRED</span>` : `<span class="badge badge-neutral">Routine</span>`}</td>
                    <td><button type="button" class="btn btn-outline btn-sm inspect-dossier-btn" data-id="${p.patientId}">Open Dossier</button></td>
                </tr>`).join("") + `</tbody></table>`;
        };

        document.getElementById("attention-patients-table").innerHTML =
            buildTable(attentionList, "No patients currently flagged for urgent clinical attention.");
        document.getElementById("authorized-patients-table").innerHTML =
            buildTable(patients, "No authorized patients yet. Patients appear once assigned or consented.");

        document.querySelectorAll(".inspect-dossier-btn").forEach(btn => {
            btn.addEventListener("click", () => {
                // Switch to patients tab if clicked from overview
                document.querySelector('.nav-item[data-section="patients"]').click();
                openDossier(btn.dataset.id);
            });
        });
    }

    async function openDossier(patientId) {
        try {
            const dossier = await API.request(`/api/doctor/patients/${patientId}/dossier`);
            const card = document.getElementById("patient-dossier-card");
            card.classList.remove("hidden");
            const p = dossier.profile;
            document.getElementById("dossier-title").textContent = `${p.fullName} (${p.patientUid}) • Blood: ${p.bloodGroup}`;

            const historyHtml = (dossier.medicalHistory || []).map(r => `
                <div class="meta-tile" style="margin-bottom:0.5rem;">
                    <strong>${API.esc(r.recordCode)} • ${API.esc(r.diagnosis)}</strong>
                    <div>${API.esc(r.treatmentPlan)} (${API.esc(r.treatmentProgress)})</div>
                    <small>${API.esc(API.formatDateTime(r.visitDate))} • Vitals: ${API.esc(r.vitalsSummary || "-")}</small>
                </div>`).join("") || "<p>No prior medical history.</p>";

            const rxHtml = (dossier.prescriptions || []).map(rx => `
                <div class="meta-tile" style="margin-bottom:0.5rem;">
                    <strong>${API.esc(rx.prescriptionCode)}</strong> (${API.esc(API.formatDateTime(rx.prescribedAt))})
                    <div>${rx.items.map(i => `${API.esc(i.brandName)} – ${API.esc(i.dosage)}, ${API.esc(i.frequency)} (${i.durationDays}d)`).join("; ")}</div>
                </div>`).join("") || "<p>No prescriptions.</p>";

            const repHtml = (dossier.reports || []).map(rep => `
                <div class="meta-tile" style="margin-bottom:0.5rem;">
                    <strong>${API.esc(rep.reportCode)} – ${API.esc(rep.testName)}</strong>
                    <span class="badge ${rep.abnormalityFlag === "CRITICAL" ? "badge-danger" : "badge-info"}">${API.esc(rep.abnormalityFlag)}</span>
                    <div>${API.esc(rep.resultSummary || rep.recommendationNotes || "Pending lab result")}</div>
                    ${rep.status !== "COMPLETED" ? `<button type="button" class="btn btn-teal btn-sm complete-rep-btn" data-rep-id="${rep.id}" style="margin-top:0.4rem;">Mark Completed (Normal)</button>` : ""}
                </div>`).join("") || "<p>No diagnostic reports.</p>";

            document.getElementById("dossier-body").innerHTML = `
                <div class="profile-meta-grid" style="margin-bottom:1rem;">
                    <div class="meta-tile"><small>Allergies</small><strong>${API.esc(p.allergies || "None")}</strong></div>
                    <div class="meta-tile"><small>Chronic Conditions</small><strong>${API.esc(p.chronicConditions || "None")}</strong></div>
                    <div class="meta-tile"><small>Care Status</small><strong>${API.esc(I18N.tEnum(p.careStatus))}</strong></div>
                    <div class="meta-tile"><small>Emergency Contact</small><strong>${API.esc(p.emergencyContactName)} (${API.esc(p.emergencyContactPhone)})</strong></div>
                </div>
                <h4>Medical History & Treatment Progress</h4>${historyHtml}
                <h4 style="margin-top:1rem;">Previous Prescriptions</h4>${rxHtml}
                <h4 style="margin-top:1rem;">Medical Reports</h4>${repHtml}`;

            document.querySelectorAll(".complete-rep-btn").forEach(b => {
                b.addEventListener("click", async () => {
                    try {
                        await API.request(`/api/doctor/reports/${b.dataset.repId}`, {
                            method: "PUT",
                            body: JSON.stringify({
                                resultSummary: "Reviewed and verified within reference range.",
                                abnormalityFlag: "NORMAL",
                                status: "COMPLETED"
                            })
                        });
                        API.showToast("Report completed.");
                        openDossier(patientId);
                    } catch (err) {
                        API.showToast(err.message, true);
                    }
                });
            });
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    function renderSchedule(schedule) {
        const el = document.getElementById("schedule-table");
        if (schedule.length === 0) {
            el.innerHTML = `<div class="alert alert-info" style="margin:0;">No appointments scheduled.</div>`;
            return;
        }
        el.innerHTML = `<table><thead><tr><th>Code</th><th>Patient</th><th>Time</th><th>Reason</th><th>Priority</th><th>Status</th><th>Update</th></tr></thead><tbody>` +
            schedule.map(a => `<tr>
                <td><strong>${API.esc(a.appointmentCode)}</strong></td>
                <td>${API.esc(a.patientName)}<br><small>${API.esc(a.patientUid)}</small></td>
                <td>${API.esc(API.formatDateTime(a.scheduledAt))}</td>
                <td>${API.esc(a.reason)}</td>
                <td><span class="badge badge-info">${API.esc(a.priorityLevel)}</span></td>
                <td><span class="badge badge-neutral">${API.esc(I18N.tEnum(a.status))}</span></td>
                <td>
                    <select class="appt-status-sel" data-id="${a.id}" style="width:auto;">
                        <option value="SCHEDULED" ${a.status === "SCHEDULED" ? "selected" : ""}>Scheduled</option>
                        <option value="CHECKED_IN" ${a.status === "CHECKED_IN" ? "selected" : ""}>Checked In</option>
                        <option value="IN_PROGRESS" ${a.status === "IN_PROGRESS" ? "selected" : ""}>In Progress</option>
                        <option value="COMPLETED" ${a.status === "COMPLETED" ? "selected" : ""}>Completed</option>
                        <option value="CANCELLED" ${a.status === "CANCELLED" ? "selected" : ""}>Cancelled</option>
                    </select>
                </td>
            </tr>`).join("") + `</tbody></table>`;

        el.querySelectorAll(".appt-status-sel").forEach(sel => {
            sel.addEventListener("change", async () => {
                try {
                    await API.request(`/api/doctor/appointments/${sel.dataset.id}/status`, {
                        method: "PUT",
                        body: JSON.stringify({ status: sel.value })
                    });
                    API.showToast("Appointment status updated.");
                    await loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    function populatePatientAndMedicineSelects(patients) {
        const patOpts = patients.length
            ? patients.map(p => `<option value="${p.patientId}">${API.esc(p.fullName)} (${API.esc(p.patientUid)})</option>`).join("")
            : `<option value="">No authorized patients</option>`;
        ["con-patient", "rx-patient", "tst-patient", "st-patient", "mon-patient", "ai-patient", "adm-pat", "lab-pat"].forEach(id => {
            const el = document.getElementById(id);
            if (el) el.innerHTML = patOpts;
        });

        const availBeds = (bedsData.beds || []).filter(b => b.status === "AVAILABLE");
        const admBed = document.getElementById("adm-bed");
        if (admBed) {
            admBed.innerHTML = availBeds.length
                ? availBeds.map(b => `<option value="${b.id}">${API.esc(b.bedCode)} – ${API.esc(b.wardName)} (${API.formatInr(b.dailyRate)}/day)</option>`).join("")
                : `<option value="">No beds available</option>`;
        }

        const labTestSel = document.getElementById("lab-test-sel");
        if (labTestSel) {
            labTestSel.innerHTML = labCatalog.map(t => `<option value="${t.id}">${API.esc(t.testName)} (${API.formatInr(t.standardFee)})</option>`).join("");
        }

        document.getElementById("rx-medicine").innerHTML = medicines.map(m =>
            `<option value="${m.id}">${API.esc(m.brandName)} – ${API.esc(m.genericName)} ${API.esc(m.strength)} (${API.formatInr(m.unitPrice)})</option>`
        ).join("");
    }

    function renderBillingAndAudits() {
        document.getElementById("chg-invoice").innerHTML = invoices.length
            ? invoices.map(b => `<option value="${b.id}">${API.esc(b.invoiceNumber)} – ${API.esc(b.patientName)} (${API.formatInr(b.totalAmount)})</option>`).join("")
            : `<option value="">No invoices available</option>`;

        document.getElementById("hospital-invoices-table").innerHTML = invoices.length
            ? `<table><thead><tr><th>Invoice</th><th>Patient</th><th>Total</th><th>Paid</th><th>Remaining</th><th>Status</th></tr></thead><tbody>` +
              invoices.map(b => `<tr>
                  <td><strong>${API.esc(b.invoiceNumber)}</strong></td>
                  <td>${API.esc(b.patientName)} (${API.esc(b.patientUid)})</td>
                  <td>${API.formatInr(b.totalAmount)}</td>
                  <td>${API.formatInr(b.paidAmount)}</td>
                  <td><strong>${API.formatInr(b.remainingAmount)}</strong></td>
                  <td><span class="badge ${b.status === "PAID" ? "badge-success" : "badge-warn"}">${API.esc(I18N.tEnum(b.status))}</span></td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No hospital invoices recorded yet.</div>`;

        document.getElementById("audit-logs-table").innerHTML = auditLogs.length
            ? `<table><thead><tr><th>Time</th><th>Actor Role</th><th>Action</th><th>Entity</th><th>Details</th></tr></thead><tbody>` +
              auditLogs.slice(0, 20).map(l => `<tr>
                  <td>${API.esc(API.formatDateTime(l.createdAt))}</td>
                  <td>${API.esc(l.actorRole)}</td>
                  <td><strong>${API.esc(l.action)}</strong></td>
                  <td>${API.esc(l.entityType)} ${API.esc(l.entityId || "")}</td>
                  <td>${API.esc(l.details)}</td>
              </tr>`).join("") + `</tbody></table>`
            : `<div class="alert alert-info" style="margin:0;">No audit entries yet.</div>`;
    }

    function renderMonitoringAlerts() {
        const el = document.getElementById("doc-open-alerts");
        if (!el) return;
        el.innerHTML = openAlerts.length
            ? openAlerts.map(a => `<div class="alert ${a.severity === "CRITICAL" ? "alert-error" : "alert-warn"}" style="display:flex;justify-content:space-between;align-items:center;gap:0.75rem;">
                  <div><strong>${API.esc(a.patient?.user?.fullName || "-")} – ${API.esc(a.parameterName)}: ${API.esc(a.observedValue)}</strong><div>${API.esc(a.message)}</div></div>
                  <button type="button" class="btn btn-outline btn-sm ack-alert-btn" data-id="${a.id}">Acknowledge</button>
              </div>`).join("")
            : `<div class="alert alert-info" style="margin:0;">No unacknowledged monitoring alerts.</div>`;
        el.querySelectorAll(".ack-alert-btn").forEach(btn => {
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
    }

    function renderAiRecords() {
        const aiSel = document.getElementById("ai-patient");
        if (aiSel && selectedAiPatientId) {
            aiSel.value = selectedAiPatientId;
        }
        const el = document.getElementById("ai-records-list");
        if (!el) return;
        el.innerHTML = aiRecords.length
            ? aiRecords.map(r => `<div class="invoice-box" style="margin-bottom:0.75rem;">
                  <div style="display:flex;justify-content:space-between;flex-wrap:wrap;gap:0.5rem;">
                      <strong>${API.esc(API.formatToken(r.analysisType))} • Risk: ${API.esc(r.riskLevel)}</strong>
                      <span class="badge ${r.approvalStatus === "APPROVED_BY_DOCTOR" ? "badge-success" : r.approvalStatus === "DISMISSED" ? "badge-neutral" : "badge-warn"}">${API.esc(API.formatToken(r.approvalStatus))}</span>
                  </div>
                  <p style="margin:0.4rem 0;white-space:pre-line;">${API.esc(r.aiSuggestion)}</p>
                  <small style="color:var(--text-muted);">Engine: ${API.esc(API.formatToken(r.engineSource))}</small>
                  ${r.approvalStatus === "PENDING_DOCTOR_REVIEW" ? `
                      <div style="margin-top:0.5rem;display:flex;gap:0.5rem;">
                          <button type="button" class="btn btn-teal btn-sm ai-review-btn" data-id="${r.id}" data-status="APPROVED_BY_DOCTOR">Approve Suggestion</button>
                          <button type="button" class="btn btn-outline btn-sm ai-review-btn" data-id="${r.id}" data-status="DISMISSED">Dismiss</button>
                      </div>` : ""}
              </div>`).join("")
            : `<div class="alert alert-info" style="margin:0;">Select an authorized patient and run an advisory AI analysis above.</div>`;

        el.querySelectorAll(".ai-review-btn").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    await API.request(`/api/ai/records/${btn.dataset.id}/review`, {
                        method: "PUT",
                        body: JSON.stringify({ approvalStatus: btn.dataset.status, doctorNotes: "Reviewed in Doctor Workstation" })
                    });
                    API.showToast("AI suggestion status updated.");
                    loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    function renderOperations() {
        const bedsEl = document.getElementById("doc-beds-table");
        if (bedsEl) {
            const adms = (bedsData.activeAdmissions || []).filter(a => a.status === "ADMITTED");
            bedsEl.innerHTML = adms.length
                ? `<table><thead><tr><th>Admission</th><th>Patient</th><th>Bed</th><th>Admitted</th><th>Action</th></tr></thead><tbody>` +
                  adms.map(a => `<tr>
                      <td><strong>${API.esc(a.admissionCode)}</strong></td>
                      <td>${API.esc(a.patient?.user?.fullName || "-")}</td>
                      <td>${API.esc(a.bed?.bedCode || "-")} (${API.esc(a.bed?.wardType || "")})</td>
                      <td>${API.esc(API.formatDateTime(a.admittedAt))}</td>
                      <td><button type="button" class="btn btn-outline btn-sm discharge-btn" data-id="${a.id}">Discharge</button></td>
                  </tr>`).join("") + `</tbody></table>`
                : `<div class="alert alert-info" style="margin:0;">Beds Available: ${bedsData.availableBeds ?? 0} / ${bedsData.totalBeds ?? 0}. No active admissions.</div>`;
            bedsEl.querySelectorAll(".discharge-btn").forEach(btn => {
                btn.addEventListener("click", async () => {
                    try {
                        await API.request(`/api/beds/admissions/${btn.dataset.id}/discharge`, {
                            method: "POST",
                            body: JSON.stringify({ dischargeSummary: "Clinically stabilized and discharged by physician." })
                        });
                        API.showToast("Patient discharged & room charge billed.");
                        loadAll();
                    } catch (err) {
                        API.showToast(err.message, true);
                    }
                });
            });
        }

        const labEl = document.getElementById("doc-lab-queue");
        if (labEl) {
            labEl.innerHTML = labReports.length
                ? `<table><thead><tr><th>Code</th><th>Test</th><th>Status</th><th>Action</th></tr></thead><tbody>` +
                  labReports.map(lr => `<tr>
                      <td><strong>${API.esc(lr.labReportCode)}</strong></td>
                      <td>${API.esc(lr.labTest?.testName || "-")}</td>
                      <td><span class="badge badge-info">${API.esc(lr.status)}</span></td>
                      <td>${lr.status === "UPLOADED" ? `<button type="button" class="btn btn-teal btn-sm review-lab-btn" data-id="${lr.id}">Doctor Approve</button>` : API.esc(lr.abnormalityFlag)}</td>
                  </tr>`).join("") + `</tbody></table>`
                : `<div class="alert alert-info" style="margin:0;">No lab reports queued.</div>`;
            labEl.querySelectorAll(".review-lab-btn").forEach(btn => {
                btn.addEventListener("click", async () => {
                    try {
                        await API.request(`/api/lab/reports/${btn.dataset.id}/review`, {
                            method: "PUT",
                            body: JSON.stringify({ abnormalityFlag: "NORMAL", doctorReviewNotes: "Reviewed and verified by physician" })
                        });
                        API.showToast("Lab report approved.");
                        loadAll();
                    } catch (err) {
                        API.showToast(err.message, true);
                    }
                });
            });
        }

        const pharmEl = document.getElementById("doc-pharmacy-queue");
        if (pharmEl) {
            const pending = pharmacyData.pendingPrescriptions || [];
            pharmEl.innerHTML = pending.length
                ? `<table><thead><tr><th>Rx Code</th><th>Patient</th><th>Items</th><th>Action</th></tr></thead><tbody>` +
                  pending.map(rx => `<tr>
                      <td><strong>${API.esc(rx.prescriptionCode)}</strong></td>
                      <td>${API.esc(rx.patient?.user?.fullName || "-")}</td>
                      <td>${rx.items.length}</td>
                      <td><button type="button" class="btn btn-primary btn-sm dispense-rx-btn" data-id="${rx.id}">Verify & Dispense</button></td>
                  </tr>`).join("") + `</tbody></table>`
                : `<div class="alert alert-info" style="margin:0;">No pending prescriptions to dispense.</div>`;
            pharmEl.querySelectorAll(".dispense-rx-btn").forEach(btn => {
                btn.addEventListener("click", async () => {
                    try {
                        await API.request("/api/pharmacy/dispense", {
                            method: "POST",
                            body: JSON.stringify({ prescriptionId: Number(btn.dataset.id) })
                        });
                        API.showToast("Prescription verified and dispensed from inventory.");
                        loadAll();
                    } catch (err) {
                        API.showToast(err.message, true);
                    }
                });
            });
        }
    }

    function renderIntegrations() {
        document.getElementById("integrations-table").innerHTML = `<table><thead><tr><th>Integration</th><th>Category</th><th>Status</th><th>Missing Credentials / Notes</th></tr></thead><tbody>` +
            integrations.map(i => `<tr>
                <td><strong>${API.esc(i.name)}</strong></td>
                <td>${API.esc(i.category)}</td>
                <td><span class="badge ${i.configured ? "badge-success" : "badge-warn"}">${API.esc(i.status)}</span></td>
                <td>${i.missingCredentials && i.missingCredentials.length ? `<code>${API.esc(i.missingCredentials.join(", "))}</code><br>` : ""}${API.esc(i.details)}</td>
            </tr>`).join("") + `</tbody></table>`;
    }

    function renderNotifications(notifs) {
        const el = document.getElementById("doc-notifications-list");
        if (notifs.length === 0) {
            el.innerHTML = `<div class="alert alert-info">No notifications yet.</div>`;
            return;
        }
        el.innerHTML = notifs.map(n => `
            <div class="alert ${n.severity === "CRITICAL" ? "alert-error" : n.severity === "WARNING" ? "alert-warn" : "alert-info"}" style="display:flex;justify-content:space-between;align-items:center;gap:1rem;">
                <div>
                    <strong>${API.esc(n.title)}</strong>
                    <div>${API.esc(n.message)}</div>
                    <small>${API.esc(API.formatDateTime(n.createdAt))}</small>
                </div>
                ${n.read ? `<span class="badge badge-neutral">Read</span>` : `<button type="button" class="btn btn-outline btn-sm doc-mark-read" data-id="${n.id}">Mark Read</button>`}
            </div>`).join("");
        el.querySelectorAll(".doc-mark-read").forEach(btn => {
            btn.addEventListener("click", async () => {
                try {
                    await API.request(`/api/doctor/notifications/${btn.dataset.id}/read`, { method: "POST" });
                    loadAll();
                } catch (err) {
                    API.showToast(err.message, true);
                }
            });
        });
    }

    // Form Handlers
    document.getElementById("doc-availability-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            await API.request("/api/doctor/availability", {
                method: "PUT",
                body: JSON.stringify({
                    availabilityStatus: document.getElementById("doc-status-sel").value,
                    emergencyDuty: document.getElementById("doc-em-duty").checked
                })
            });
            API.showToast("Availability updated.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("consultation-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("con-patient").value;
        if (!patientId) return;
        try {
            await API.request("/api/doctor/consultations", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(patientId),
                    chiefComplaint: document.getElementById("con-complaint").value.trim(),
                    diagnosis: document.getElementById("con-diagnosis").value.trim(),
                    treatmentPlan: document.getElementById("con-plan").value.trim(),
                    treatmentProgress: document.getElementById("con-progress").value,
                    vitalsSummary: document.getElementById("con-vitals").value.trim(),
                    clinicalAttentionRequired: document.getElementById("con-attention").checked
                })
            });
            e.target.reset();
            API.showToast("Consultation record saved.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("prescription-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("rx-patient").value;
        if (!patientId) return;
        try {
            await API.request("/api/doctor/prescriptions", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(patientId),
                    instructions: document.getElementById("rx-instructions").value.trim(),
                    items: [{
                        medicineId: Number(document.getElementById("rx-medicine").value),
                        dosage: document.getElementById("rx-dosage").value.trim(),
                        frequency: document.getElementById("rx-freq").value.trim(),
                        durationDays: Number(document.getElementById("rx-days").value),
                        quantity: Number(document.getElementById("rx-qty").value)
                    }]
                })
            });
            API.showToast("Digital prescription issued & pharmacy charge recorded.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("test-recommend-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("tst-patient").value;
        if (!patientId) return;
        try {
            await API.request("/api/doctor/reports", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(patientId),
                    testName: document.getElementById("tst-name").value.trim(),
                    testCategory: document.getElementById("tst-category").value,
                    recommendationNotes: document.getElementById("tst-notes").value.trim()
                })
            });
            document.getElementById("tst-name").value = "";
            document.getElementById("tst-notes").value = "";
            API.showToast("Diagnostic test recommended.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("patient-status-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("st-patient").value;
        if (!patientId) return;
        try {
            await API.request(`/api/doctor/patients/${patientId}/status`, {
                method: "PUT",
                body: JSON.stringify({
                    careStatus: document.getElementById("st-care-status").value,
                    notes: document.getElementById("st-notes").value.trim()
                })
            });
            API.showToast("Patient status updated.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("add-charge-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const billingId = document.getElementById("chg-invoice").value;
        if (!billingId) return;
        try {
            await API.request(`/api/billing/hospital/invoices/${billingId}/charges`, {
                method: "POST",
                body: JSON.stringify({
                    category: document.getElementById("chg-category").value,
                    description: document.getElementById("chg-desc").value.trim(),
                    quantity: Number(document.getElementById("chg-qty").value),
                    unitAmount: Number(document.getElementById("chg-amt").value)
                })
            });
            document.getElementById("chg-desc").value = "";
            API.showToast("Charge added and recorded in audit log.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("doc-vitals-form")?.addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("mon-patient").value;
        if (!patientId) return;
        try {
            await API.request("/api/monitoring/readings", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(patientId),
                    heartRate: Number(document.getElementById("mon-hr").value),
                    systolicBp: Number(document.getElementById("mon-sbp").value),
                    diastolicBp: Number(document.getElementById("mon-dbp").value),
                    spo2: Number(document.getElementById("mon-spo2").value),
                    temperatureC: Number(document.getElementById("mon-temp").value),
                    notes: document.getElementById("mon-notes").value.trim()
                })
            });
            API.showToast("Vital signs recorded.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("ai-patient")?.addEventListener("change", async (e) => {
        selectedAiPatientId = e.target.value;
        if (!selectedAiPatientId) return;
        try {
            aiRecords = await API.request(`/api/ai/patient/${selectedAiPatientId}`);
            renderAiRecords();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("ai-analyze-form")?.addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("ai-patient").value;
        if (!patientId) return;
        selectedAiPatientId = patientId;
        try {
            await API.request("/api/ai/analyze", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(patientId),
                    analysisType: document.getElementById("ai-type").value
                })
            });
            aiRecords = await API.request(`/api/ai/patient/${patientId}`);
            API.showToast("Advisory AI analysis generated (pending doctor approval).");
            renderAiRecords();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("doc-admit-form")?.addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("adm-pat").value;
        const bedId = document.getElementById("adm-bed").value;
        if (!patientId || !bedId) return;
        try {
            await API.request("/api/beds/admit", {
                method: "POST",
                body: JSON.stringify({
                    patientId: Number(patientId),
                    bedId: Number(bedId),
                    admissionType: document.getElementById("adm-type").value,
                    reason: document.getElementById("adm-reason").value.trim()
                })
            });
            API.showToast("Patient admitted to bed.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("doc-book-lab-form")?.addEventListener("submit", async (e) => {
        e.preventDefault();
        const patientId = document.getElementById("lab-pat").value;
        const labTestId = document.getElementById("lab-test-sel").value;
        if (!patientId || !labTestId) return;
        try {
            await API.request("/api/lab/reports", {
                method: "POST",
                body: JSON.stringify({ patientId: Number(patientId), labTestId: Number(labTestId) })
            });
            API.showToast("Laboratory test ordered and billed.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    loadAll();
})();
