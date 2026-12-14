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
    } else if (session.role === "ROLE_DOCTOR") {
        document.getElementById("tm-doctor-wrap")?.classList.add("hidden");
    }

    let rtcConfig = { iceServers: [] };
    let activeSessionId = null;
    let activeRoomCode = null;
    let peerConn = null;
    let localStream = null;
    let signalPoller = null;
    let addedIceKeys = new Set();
    let cachedSessions = [];

    I18N.onLanguageChange(() => {
        renderSessions(cachedSessions);
        if (activeSessionId && activeRoomCode) {
            document.getElementById("tm-room-title").textContent = `${I18N.t("tm.room.title")} – ${activeRoomCode}`;
        }
    });

    function setSignalStatus(msg, level = "info") {
        const box = document.getElementById("tm-signal-status");
        if (!box) return;
        box.className = "alert alert-" + level;
        box.textContent = msg;
    }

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

            cachedSessions = sessions || [];
            renderSessions(cachedSessions);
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
                <td><span class="badge ${s.status === "COMPLETED" ? "badge-success" : s.status === "IN_CALL" ? "badge-warn" : "badge-info"}">${API.esc(API.formatToken(s.status))}</span></td>
                <td>${s.status !== "COMPLETED" ? `<button type="button" class="btn btn-teal btn-sm join-tm-btn" data-id="${s.id}" data-code="${API.esc(s.sessionCode)}">${API.esc(I18N.t("tm.btn.open"))}</button>` : API.esc(s.consultationNotes || I18N.t("enum.COMPLETED"))}</td>
            </tr>`).join("") + `</tbody></table>`;

        el.querySelectorAll(".join-tm-btn").forEach(btn => {
            btn.addEventListener("click", () => openRoom(Number(btn.dataset.id), btn.dataset.code));
        });
    }

    function openRoom(id, code) {
        activeSessionId = id;
        activeRoomCode = code;
        addedIceKeys = new Set();
        document.getElementById("tm-call-room").classList.remove("hidden");
        document.getElementById("tm-room-title").textContent = `${I18N.t("tm.room.title")} – ${code}`;
        document.getElementById("tm-doctor-complete-wrap").classList.toggle("hidden", session.role !== "ROLE_DOCTOR");
        setSignalStatus(`Consultation room ${code} opened. Enable Camera & Mic, then click Connect Peer (WebRTC).`, "info");
    }

    document.getElementById("tm-start-media-btn").addEventListener("click", async () => {
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
            setSignalStatus("Browser WebRTC mediaDevices API is unavailable in this context (requires HTTPS/localhost).", "warn");
            API.showToast("Browser WebRTC mediaDevices API unavailable in this context.", true);
            return;
        }
        try {
            localStream = await navigator.mediaDevices.getUserMedia({ video: true, audio: true });
            document.getElementById("tm-local-video").srcObject = localStream;
            setSignalStatus("Local camera & microphone active. Click Connect Peer (WebRTC) to establish peer signaling.", "success");
            API.showToast("Camera and microphone active.");
        } catch (err) {
            setSignalStatus("Camera/microphone permission unavailable: " + err.message + " (Audio/video optional for signaling).", "warn");
            API.showToast("Camera/mic permission error: " + err.message, true);
        }
    });

    document.getElementById("tm-connect-btn").addEventListener("click", async () => {
        if (!activeSessionId) return;
        if (peerConn) { peerConn.close(); peerConn = null; }
        addedIceKeys = new Set();
        setSignalStatus("Initializing peer-to-peer WebRTC connection...", "info");
        try {
            peerConn = new RTCPeerConnection(rtcConfig);
            const remoteVideo = document.getElementById("tm-remote-video");
            peerConn.ontrack = (ev) => {
                if (ev.streams && ev.streams[0]) remoteVideo.srcObject = ev.streams[0];
            };
            peerConn.onconnectionstatechange = () => {
                if (!peerConn) return;
                if (peerConn.connectionState === "connected") {
                    setSignalStatus("Peer-to-peer encrypted audio/video connected.", "success");
                } else if (peerConn.connectionState === "failed" || peerConn.connectionState === "disconnected") {
                    setSignalStatus("Peer connection state: " + peerConn.connectionState + ".", "warn");
                }
            };
            if (localStream) {
                localStream.getTracks().forEach(t => peerConn.addTrack(t, localStream));
            }
            const gatheredIce = [];
            peerConn.onicecandidate = async (ev) => {
                if (ev.candidate && activeSessionId) {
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
                setSignalStatus("WebRTC offer published. Waiting for patient to join and answer...", "success");
                API.showToast("WebRTC offer published. Waiting for patient answer...");
                startSignalPolling();
            } else {
                const s = await API.request(`/api/telemedicine/sessions/${activeSessionId}`);
                if (!s.doctorOfferSdp) {
                    peerConn.close();
                    peerConn = null;
                    setSignalStatus("Waiting for the assigned Doctor to start the WebRTC offer first.", "warn");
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
                setSignalStatus("WebRTC answer transmitted. Exchanging ICE candidates with doctor...", "success");
                API.showToast("WebRTC answer sent.");
                startSignalPolling();
            }
        } catch (err) {
            if (peerConn) { peerConn.close(); peerConn = null; }
            setSignalStatus("WebRTC signaling error: " + err.message, "error");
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
                    setSignalStatus("Patient joined call & WebRTC SDP answer applied.", "success");
                }
                const peerIceRaw = session.role === "ROLE_DOCTOR"
                    ? s.patientIceCandidatesJson
                    : (s.doctorIceCandidatesJson || s.iceCandidatesJson);
                if (peerIceRaw) {
                    const list = JSON.parse(peerIceRaw);
                    for (const c of list) {
                        const key = JSON.stringify(c);
                        if (!addedIceKeys.has(key)) {
                            addedIceKeys.add(key);
                            await peerConn.addIceCandidate(new RTCIceCandidate(c)).catch(() => {});
                        }
                    }
                }
            } catch (_) {}
        }, 2500);
    }

    document.getElementById("tm-hangup-btn").addEventListener("click", async () => {
        const closingId = activeSessionId;
        clearInterval(signalPoller);
        if (peerConn) { peerConn.close(); peerConn = null; }
        if (localStream) { localStream.getTracks().forEach(t => t.stop()); localStream = null; }
        const lv = document.getElementById("tm-local-video");
        const rv = document.getElementById("tm-remote-video");
        if (lv) lv.srcObject = null;
        if (rv) rv.srcObject = null;
        activeSessionId = null;
        activeRoomCode = null;
        addedIceKeys = new Set();
        document.getElementById("tm-call-room").classList.add("hidden");
        if (closingId) {
            await API.request(`/api/telemedicine/sessions/${closingId}/signal`, {
                method: "PUT",
                body: JSON.stringify({ status: "WAITING_ROOM" })
            }).catch(() => {});
            loadAll();
        }
        API.showToast("Call disconnected.");
    });

    document.getElementById("tm-schedule-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        const dt = document.getElementById("tm-datetime").value;
        if (!dt) return;
        const patVal = document.getElementById("tm-patient")?.value;
        if (session.role === "ROLE_DOCTOR" && !patVal) {
            API.showToast("No authorized patient selected.", true);
            return;
        }
        try {
            await API.request("/api/telemedicine/sessions", {
                method: "POST",
                body: JSON.stringify({
                    doctorId: session.role === "ROLE_DOCTOR" ? null : Number(document.getElementById("tm-doctor").value),
                    patientId: session.role === "ROLE_DOCTOR" ? Number(patVal) : null,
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
