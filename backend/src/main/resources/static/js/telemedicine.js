(function () {
    const I18N = window.DHMS_I18N;
    const API = window.DHMS_API;
    const session = API.requireRole(["ROLE_PATIENT", "ROLE_DOCTOR"]);
    if (!session) return;

    I18N.mountLanguageSelector(document.getElementById("lang-switcher"));
    I18N.applyTranslations();

    document.getElementById("logout-btn").addEventListener("click", API.logout);
    document.getElementById("tm-back-btn").addEventListener("click", () => {
        window.location.href = session.role === "ROLE_DOCTOR" ? "/doctor-dashboard.html" : "/patient-dashboard.html";
    });

    if (session.role === "ROLE_PATIENT") {
        document.getElementById("tm-patient-wrap").classList.add("hidden");
    }

    let rtcConfig = { iceServers: [] };
    let activeSessionId = null;
    let peerConn = null;
    let localStream = null;
    let signalPoller = null;

    async function loadAll() {
        try {
            const [cfg, docs, sessions] = await Promise.all([
                API.request("/api/telemedicine/config"),
                API.request("/api/public/doctors"),
                API.request("/api/telemedicine/sessions")
            ]);
            rtcConfig = { iceServers: cfg.iceServers || [] };
            document.getElementById("tm-rtc-banner").textContent =
                `${cfg.status?.name || "WebRTC"}: ${cfg.status?.details || "Ready"}`;

            document.getElementById("tm-doctor").innerHTML = (docs || []).map(d =>
                `<option value="${d.doctorId}">Dr. ${API.esc(d.fullName)} (${API.esc(d.specialization)})</option>`
            ).join("");

            if (session.role === "ROLE_DOCTOR") {
                const docDash = await API.request("/api/doctor/dashboard");
                const pats = docDash.patients || [];
                document.getElementById("tm-patient").innerHTML = pats.length
                    ? pats.map(p => `<option value="${p.patientId}">${API.esc(p.fullName)} (${API.esc(p.patientUid)})</option>`).join("")
                    : `<option value="">No authorized patients</option>`;
            }

            renderSessions(sessions || []);
        } catch (err) {
            API.showToast(err.message, true);
        }
    }

    function renderSessions(sessions) {
        const el = document.getElementById("tm-sessions-table");
        if (sessions.length === 0) {
            el.innerHTML = `<div class="alert alert-info" style="margin:0;">No telemedicine sessions scheduled yet.</div>`;
            return;
        }
        el.innerHTML = `<table><thead><tr><th>Code</th><th>Doctor</th><th>Patient</th><th>Scheduled</th><th>Status</th><th>Action</th></tr></thead><tbody>` +
            sessions.map(s => `<tr>
                <td><strong>${API.esc(s.sessionCode)}</strong></td>
                <td>Dr. ${API.esc(s.doctor?.user?.fullName || "-")}</td>
                <td>${API.esc(s.patient?.user?.fullName || "-")}</td>
                <td>${API.esc(API.formatDateTime(s.scheduledAt))}</td>
                <td><span class="badge badge-info">${API.esc(s.status)}</span></td>
                <td>${s.status !== "COMPLETED" ? `<button type="button" class="btn btn-teal btn-sm join-tm-btn" data-id="${s.id}" data-code="${API.esc(s.sessionCode)}">Open Room</button>` : API.esc(s.consultationNotes || "Completed")}</td>
            </tr>`).join("") + `</tbody></table>`;

        el.querySelectorAll(".join-tm-btn").forEach(btn => {
            btn.addEventListener("click", () => openRoom(Number(btn.dataset.id), btn.dataset.code));
        });
    }

    function openRoom(id, code) {
        activeSessionId = id;
        document.getElementById("tm-call-room").classList.remove("hidden");
        document.getElementById("tm-room-title").textContent = `WebRTC Consultation Room – ${code}`;
        document.getElementById("tm-doctor-complete-wrap").classList.toggle("hidden", session.role !== "ROLE_DOCTOR");
    }

    document.getElementById("tm-start-media-btn").addEventListener("click", async () => {
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
            API.showToast("Browser WebRTC mediaDevices API unavailable in this context.", true);
            return;
        }
        try {
            localStream = await navigator.mediaDevices.getUserMedia({ video: true, audio: true });
            document.getElementById("tm-local-video").srcObject = localStream;
            API.showToast("Camera and microphone active.");
        } catch (err) {
            API.showToast("Camera/mic permission error: " + err.message, true);
        }
    });

    document.getElementById("tm-connect-btn").addEventListener("click", async () => {
        if (!activeSessionId) return;
        try {
            peerConn = new RTCPeerConnection(rtcConfig);
            const remoteVideo = document.getElementById("tm-remote-video");
            peerConn.ontrack = (ev) => {
                if (ev.streams && ev.streams[0]) remoteVideo.srcObject = ev.streams[0];
            };
            if (localStream) {
                localStream.getTracks().forEach(t => peerConn.addTrack(t, localStream));
            }
            const gatheredIce = [];
            peerConn.onicecandidate = async (ev) => {
                if (ev.candidate) {
                    gatheredIce.push(ev.candidate);
                    await API.request(`/api/telemedicine/sessions/${activeSessionId}/signal`, {
                        method: "PUT",
                        body: JSON.stringify({ iceCandidatesJson: JSON.stringify(gatheredIce) })
                    }).catch(() => {});
                }
            };

            if (session.role === "ROLE_DOCTOR") {
                const offer = await peerConn.createOffer({ offerToReceiveAudio: true, offerToReceiveVideo: true });
                await peerConn.setLocalDescription(offer);
                await API.request(`/api/telemedicine/sessions/${activeSessionId}/signal`, {
                    method: "PUT",
                    body: JSON.stringify({ offerSdp: JSON.stringify(offer), status: "IN_CALL" })
                });
                API.showToast("WebRTC offer published. Waiting for patient answer...");
                startSignalPolling();
            } else {
                const s = await API.request(`/api/telemedicine/sessions/${activeSessionId}`);
                if (!s.doctorOfferSdp) {
                    API.showToast("Waiting for doctor to initiate WebRTC offer.", true);
                    return;
                }
                await peerConn.setRemoteDescription(new RTCSessionDescription(JSON.parse(s.doctorOfferSdp)));
                const answer = await peerConn.createAnswer();
                await peerConn.setLocalDescription(answer);
                await API.request(`/api/telemedicine/sessions/${activeSessionId}/signal`, {
                    method: "PUT",
                    body: JSON.stringify({ answerSdp: JSON.stringify(answer), status: "IN_CALL" })
                });
                API.showToast("WebRTC answer sent.");
                startSignalPolling();
            }
        } catch (err) {
            API.showToast("WebRTC signaling error: " + err.message, true);
        }
    });

    function startSignalPolling() {
        clearInterval(signalPoller);
        signalPoller = setInterval(async () => {
            if (!activeSessionId || !peerConn) return;
            try {
                const s = await API.request(`/api/telemedicine/sessions/${activeSessionId}`);
                if (session.role === "ROLE_DOCTOR" && s.patientAnswerSdp && !peerConn.currentRemoteDescription) {
                    await peerConn.setRemoteDescription(new RTCSessionDescription(JSON.parse(s.patientAnswerSdp)));
                }
                if (s.iceCandidatesJson) {
                    const list = JSON.parse(s.iceCandidatesJson);
                    for (const c of list) {
                        await peerConn.addIceCandidate(new RTCIceCandidate(c)).catch(() => {});
                    }
                }
            } catch (_) {}
        }, 2500);
    }

    document.getElementById("tm-hangup-btn").addEventListener("click", () => {
        clearInterval(signalPoller);
        if (peerConn) { peerConn.close(); peerConn = null; }
        if (localStream) { localStream.getTracks().forEach(t => t.stop()); localStream = null; }
        document.getElementById("tm-call-room").classList.add("hidden");
    });

    document.getElementById("tm-schedule-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const dt = document.getElementById("tm-datetime").value;
        if (!dt) return;
        try {
            await API.request("/api/telemedicine/sessions", {
                method: "POST",
                body: JSON.stringify({
                    doctorId: Number(document.getElementById("tm-doctor").value),
                    patientId: session.role === "ROLE_DOCTOR" ? Number(document.getElementById("tm-patient").value || 0) : null,
                    scheduledAt: new Date(dt).toISOString()
                })
            });
            API.showToast("Telemedicine consultation scheduled.");
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    document.getElementById("tm-complete-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        if (!activeSessionId) return;
        const fup = document.getElementById("tm-followup").value;
        try {
            await API.request(`/api/telemedicine/sessions/${activeSessionId}/complete`, {
                method: "POST",
                body: JSON.stringify({
                    consultationNotes: document.getElementById("tm-notes").value.trim(),
                    followUpAt: fup ? new Date(fup).toISOString() : null
                })
            });
            API.showToast("Consultation completed & follow-up saved.");
            document.getElementById("tm-hangup-btn").click();
            loadAll();
        } catch (err) {
            API.showToast(err.message, true);
        }
    });

    loadAll();
})();
