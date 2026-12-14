(function () {
    const I18N = window.DHMS_I18N;
    const API = window.DHMS_API;

    I18N.mountLanguageSelector(document.getElementById("lang-switcher"));
    I18N.applyTranslations();

    const existing = API.getSession();
    if (existing.token) {
        redirectByRole(existing.role);
        return;
    }

    function redirectByRole(role) {
        if (role === "ROLE_PATIENT") window.location.href = "/patient-dashboard.html";
        else if (role === "ROLE_DOCTOR") window.location.href = "/doctor-dashboard.html";
        else if (role === "ROLE_NURSE") window.location.href = "/nurse-dashboard.html";
        else if (role === "ROLE_ADMIN") window.location.href = "/admin-dashboard.html";
    }

    // Sync bottom quick language pills with I18N engine
    function syncLanguagePills() {
        const cur = I18N.getCurrentLanguage();
        document.querySelectorAll(".lang-pill-btn").forEach(btn => {
            btn.classList.toggle("active", btn.dataset.lang === cur);
        });
    }
    document.querySelectorAll(".lang-pill-btn").forEach(btn => {
        btn.addEventListener("click", () => I18N.setLanguage(btn.dataset.lang, true));
    });
    syncLanguagePills();

    // Two-Section Mode Switching: Original Portal vs Hackathon Judge Demo
    const secOriginal = document.getElementById("section-original");
    const secJudge = document.getElementById("section-judge-demo");

    function setExperienceMode(mode) {
        document.querySelectorAll(".mode-btn").forEach(b => b.classList.toggle("active", b.dataset.mode === mode));
        secOriginal.classList.toggle("hidden", mode !== "original");
        secJudge.classList.toggle("hidden", mode !== "judge");
    }

    document.querySelectorAll(".mode-btn").forEach(btn => {
        btn.addEventListener("click", () => setExperienceMode(btn.dataset.mode));
    });
    document.getElementById("back-to-original-btn").addEventListener("click", () => setExperienceMode("original"));

    // Unified Card State (Role + Login/Register)
    const ROLE_META = {
        PATIENT: { regBtnKey: "btn.register.patient", cardClass: "role-patient", btnClass: "btn-primary" },
        DOCTOR: { regBtnKey: "btn.register.doctor", cardClass: "role-doctor", btnClass: "btn-teal" },
        NURSE: { regBtnKey: "btn.register.nurse", cardClass: "role-nurse", btnClass: "btn-primary" },
        ADMIN: { regBtnKey: "btn.register.admin", cardClass: "role-admin", btnClass: "btn-teal" }
    };

    let activeRole = "PATIENT";
    let activeView = "login";

    const card = document.getElementById("unified-portal-card");
    const alertBox = document.getElementById("unified-auth-alert");
    const loginForm = document.getElementById("unified-login-form");
    const registerForm = document.getElementById("unified-register-form");
    const loginBtn = document.getElementById("login-submit-btn");
    const regBtn = document.getElementById("register-submit-btn");
    const portalHeading = document.getElementById("portal-heading");
    const portalSubheading = document.getElementById("portal-subheading");

    const patDobEl = document.getElementById("pat-dob");
    if (patDobEl) patDobEl.max = new Date().toISOString().split("T")[0];

    // Restore remembered email (never password)
    const rememberedEmail = localStorage.getItem("dhms_remembered_email");
    if (rememberedEmail) {
        document.getElementById("login-email").value = rememberedEmail;
        document.getElementById("remember-email-chk").checked = true;
    }

    // Password Eye Toggle
    document.getElementById("toggle-pass-btn").addEventListener("click", () => {
        const inp = document.getElementById("login-password");
        inp.type = inp.type === "password" ? "text" : "password";
    });

    function showAlert(msg, isError = true) {
        alertBox.textContent = msg;
        alertBox.className = "alert " + (isError ? "alert-error" : "alert-success");
        alertBox.classList.remove("hidden");
    }

    function syncRoleFieldsRequiredState() {
        const groups = {
            PATIENT: ["pat-dob", "pat-gender", "pat-blood", "pat-ec-name", "pat-ec-phone", "pat-address", "pat-consent"],
            DOCTOR: ["doc-spec", "doc-dept", "doc-license", "doc-qual", "doc-fee"],
            NURSE: ["nrs-dept", "nrs-ward", "nrs-license"],
            ADMIN: []
        };
        Object.entries(groups).forEach(([role, ids]) => {
            const container = document.getElementById("reg-fields-" + role);
            const isSelected = role === activeRole;
            if (container) container.classList.toggle("hidden", !isSelected);
            ids.forEach(id => {
                const el = document.getElementById(id);
                if (el) el.required = isSelected && activeView === "register";
            });
        });
    }

    function refreshPortalView() {
        const meta = ROLE_META[activeRole];
        card.className = "portal-card " + meta.cardClass;
        regBtn.setAttribute("data-i18n", meta.regBtnKey);
        loginBtn.className = "btn btn-full " + meta.btnClass;
        regBtn.className = "btn " + meta.btnClass;

        if (portalHeading && portalSubheading) {
            if (activeView === "register") {
                portalHeading.setAttribute("data-i18n", "register.heading");
                portalHeading.textContent = "Create Your Account";
                portalSubheading.setAttribute("data-i18n", "register.sub");
                portalSubheading.textContent = "Register cleanly with role-based clinical security";
            } else {
                portalHeading.setAttribute("data-i18n", "welcome.title");
                portalHeading.textContent = "Welcome Back!";
                portalSubheading.setAttribute("data-i18n", "welcome.sub");
                portalSubheading.textContent = "Login to access your personalized dashboard";
            }
        }

        const baseRegFields = ["reg-name", "reg-email", "reg-phone", "reg-pass"];
        const isPublicRegBlocked = activeView === "register" && activeRole === "ADMIN";
        baseRegFields.forEach(id => {
            const el = document.getElementById(id);
            if (el) {
                el.required = activeView === "register" && !isPublicRegBlocked;
                el.closest(".form-group")?.classList.toggle("hidden", isPublicRegBlocked);
            }
        });
        regBtn.classList.toggle("hidden", isPublicRegBlocked);

        loginForm.classList.toggle("hidden", activeView !== "login");
        registerForm.classList.toggle("hidden", activeView !== "register");
        alertBox.classList.add("hidden");

        syncRoleFieldsRequiredState();
        I18N.applyTranslations(card);
    }

    document.querySelectorAll(".role-pill").forEach(pill => {
        pill.addEventListener("click", () => {
            document.querySelectorAll(".role-pill").forEach(p => p.classList.remove("active"));
            pill.classList.add("active");
            activeRole = pill.dataset.role;
            refreshPortalView();
        });
    });

    document.getElementById("switch-to-register-btn").addEventListener("click", () => {
        activeView = "register";
        refreshPortalView();
    });

    document.getElementById("switch-to-login-btn").addEventListener("click", () => {
        activeView = "login";
        refreshPortalView();
    });

    I18N.onLanguageChange(() => {
        syncLanguagePills();
        refreshPortalView();
    });

    // Unified Login
    loginForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const email = document.getElementById("login-email").value.trim();
        if (document.getElementById("remember-email-chk").checked) {
            localStorage.setItem("dhms_remembered_email", email);
        } else {
            localStorage.removeItem("dhms_remembered_email");
        }
        try {
            const totpVal = document.getElementById("login-totp").value.trim();
            const resp = await API.request("/api/auth/login", {
                method: "POST",
                body: JSON.stringify({
                    email,
                    password: document.getElementById("login-password").value,
                    portal: activeRole,
                    totpCode: totpVal || null
                })
            });
            API.saveSession(resp);
            redirectByRole(resp.role);
        } catch (err) {
            showAlert(err.message, true);
        }
    });

    // Unified Registration
    registerForm.addEventListener("submit", async (e) => {
        e.preventDefault();
        const base = {
            fullName: document.getElementById("reg-name").value.trim(),
            email: document.getElementById("reg-email").value.trim(),
            phone: document.getElementById("reg-phone").value.trim(),
            password: document.getElementById("reg-pass").value,
            preferredLanguage: I18N.getCurrentLanguage()
        };

        let endpoint = "/api/auth/register/patient";
        let payload = base;

        if (activeRole === "PATIENT") {
            endpoint = "/api/auth/register/patient";
            payload = Object.assign({}, base, {
                dateOfBirth: document.getElementById("pat-dob").value,
                gender: document.getElementById("pat-gender").value,
                bloodGroup: document.getElementById("pat-blood").value,
                address: document.getElementById("pat-address").value.trim(),
                emergencyContactName: document.getElementById("pat-ec-name").value.trim(),
                emergencyContactPhone: document.getElementById("pat-ec-phone").value.trim(),
                allergies: document.getElementById("pat-allergies").value.trim(),
                chronicConditions: document.getElementById("pat-chronic").value.trim(),
                privacyConsentAccepted: document.getElementById("pat-consent").checked
            });
        } else if (activeRole === "DOCTOR") {
            endpoint = "/api/auth/register/doctor";
            payload = Object.assign({}, base, {
                specialization: document.getElementById("doc-spec").value.trim(),
                department: document.getElementById("doc-dept").value.trim(),
                licenseNumber: document.getElementById("doc-license").value.trim(),
                qualification: document.getElementById("doc-qual").value.trim(),
                consultationFee: Number(document.getElementById("doc-fee").value || 0),
                emergencyDuty: document.getElementById("doc-emergency").checked
            });
        } else if (activeRole === "NURSE") {
            endpoint = "/api/auth/register/nurse";
            payload = Object.assign({}, base, {
                department: document.getElementById("nrs-dept").value.trim(),
                wardAssigned: document.getElementById("nrs-ward").value.trim(),
                licenseNumber: document.getElementById("nrs-license").value.trim()
            });
        } else if (activeRole === "ADMIN") {
            endpoint = "/api/auth/register/admin";
        }

        try {
            const resp = await API.request(endpoint, {
                method: "POST",
                body: JSON.stringify(payload)
            });
            API.saveSession(resp);
            redirectByRole(resp.role);
        } catch (err) {
            const detail = err.fieldErrors ? " (" + Object.entries(err.fieldErrors).map(([k, v]) => k + ": " + v).join("; ") + ")" : "";
            showAlert(err.message + detail, true);
        }
    });

    // Hackathon Judge Demo Bootstrap & 1-Click Real JWT Launch
    let cachedDemoAccounts = null;
    const judgeAlert = document.getElementById("judge-demo-alert");

    async function ensureDemoScenario() {
        if (cachedDemoAccounts) return cachedDemoAccounts;
        const resp = await API.request("/api/public/demo-bootstrap", { method: "POST" });
        cachedDemoAccounts = resp.accounts;
        judgeAlert.className = "alert alert-success";
        judgeAlert.textContent = "Live clinical scenario initialized in database (Patient, Doctor, Nurse, Admin, Vitals, Lab, AI Risk, Telemedicine & Critical Emergency AMB-CHN-108). Click any role below to launch!";
        judgeAlert.classList.remove("hidden");
        return cachedDemoAccounts;
    }

    document.getElementById("init-judge-demo-btn").addEventListener("click", async () => {
        try {
            await ensureDemoScenario();
        } catch (err) {
            judgeAlert.className = "alert alert-error";
            judgeAlert.textContent = err.message;
            judgeAlert.classList.remove("hidden");
        }
    });

    document.querySelectorAll(".judge-launch-btn").forEach(btn => {
        btn.addEventListener("click", async () => {
            const role = btn.dataset.role;
            try {
                const accounts = await ensureDemoScenario();
                const creds = accounts[role];
                const resp = await API.request("/api/auth/login", {
                    method: "POST",
                    body: JSON.stringify({
                        email: creds.email,
                        password: creds.password,
                        portal: role
                    })
                });
                API.saveSession(resp);
                redirectByRole(resp.role);
            } catch (err) {
                judgeAlert.className = "alert alert-error";
                judgeAlert.textContent = err.message;
                judgeAlert.classList.remove("hidden");
            }
        });
    });

    // Forgot Password Modal
    const modal = document.getElementById("forgot-modal");
    const forgotAlert = document.getElementById("forgot-alert");
    document.getElementById("open-forgot-btn").addEventListener("click", () => {
        forgotAlert.classList.add("hidden");
        modal.classList.remove("hidden");
    });
    document.getElementById("close-forgot-modal").addEventListener("click", () => {
        modal.classList.add("hidden");
    });

    document.getElementById("forgot-request-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            const resp = await API.request("/api/auth/forgot-password", {
                method: "POST",
                body: JSON.stringify({ email: document.getElementById("forgot-email").value.trim() })
            });
            forgotAlert.className = "alert alert-info";
            if (resp.resetToken) {
                forgotAlert.textContent = "SMTP not configured on server; local reset token (15m): " + resp.resetToken;
                document.getElementById("reset-token-input").value = resp.resetToken;
            } else if (resp.delivery === "NONE") {
                forgotAlert.className = "alert alert-warn";
                forgotAlert.textContent = "Reset request recorded, but outbound SMTP email relay is not configured on this server. Contact your hospital administrator or use the Hackathon Judge Demo.";
            } else {
                forgotAlert.textContent = "If the account exists, reset instructions have been sent.";
            }
            forgotAlert.classList.remove("hidden");
        } catch (err) {
            forgotAlert.className = "alert alert-error";
            forgotAlert.textContent = err.message;
            forgotAlert.classList.remove("hidden");
        }
    });

    document.getElementById("reset-confirm-form").addEventListener("submit", async (e) => {
        e.preventDefault();
        try {
            await API.request("/api/auth/reset-password", {
                method: "POST",
                body: JSON.stringify({
                    resetToken: document.getElementById("reset-token-input").value.trim(),
                    newPassword: document.getElementById("reset-new-password").value
                })
            });
            forgotAlert.className = "alert alert-success";
            forgotAlert.textContent = "Password updated successfully. You may now sign in.";
            forgotAlert.classList.remove("hidden");
        } catch (err) {
            forgotAlert.className = "alert alert-error";
            forgotAlert.textContent = err.message;
            forgotAlert.classList.remove("hidden");
        }
    });

    refreshPortalView();
})();
