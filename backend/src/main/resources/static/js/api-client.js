(function () {
    function getSession() {
        return {
            token: localStorage.getItem("dhms_token"),
            role: localStorage.getItem("dhms_role"),
            fullName: localStorage.getItem("dhms_name"),
            email: localStorage.getItem("dhms_email"),
            identifier: localStorage.getItem("dhms_identifier")
        };
    }

    function saveSession(authResp) {
        localStorage.setItem("dhms_token", authResp.token);
        localStorage.setItem("dhms_role", authResp.role);
        localStorage.setItem("dhms_name", authResp.fullName);
        localStorage.setItem("dhms_email", authResp.email);
        localStorage.setItem("dhms_identifier", authResp.portalIdentifier || "");
        if (authResp.preferredLanguage && window.DHMS_I18N) {
            window.DHMS_I18N.setLanguage(authResp.preferredLanguage, false);
        }
    }

    function clearSession() {
        localStorage.removeItem("dhms_token");
        localStorage.removeItem("dhms_role");
        localStorage.removeItem("dhms_name");
        localStorage.removeItem("dhms_email");
        localStorage.removeItem("dhms_identifier");
    }

    async function request(url, options = {}) {
        const headers = Object.assign({ "Content-Type": "application/json" }, options.headers || {});
        const token = localStorage.getItem("dhms_token");
        if (token) {
            headers["Authorization"] = "Bearer " + token;
        }
        const resp = await fetch(url, Object.assign({}, options, { headers }));
        const text = await resp.text();
        let data = null;
        try {
            data = text ? JSON.parse(text) : null;
        } catch (_) {
            data = { message: text };
        }
        if (!resp.ok) {
            const errCode = data?.errorCode || "";
            const msg = window.DHMS_I18N
                ? window.DHMS_I18N.tError(errCode, data?.message)
                : (data?.message || "Request failed");
            const err = new Error(msg);
            err.status = resp.status;
            err.errorCode = errCode;
            err.fieldErrors = data?.fieldErrors || null;
            if (resp.status === 401 && !url.startsWith("/api/auth/login")) {
                clearSession();
                if (window.location.pathname !== "/" && window.location.pathname !== "/index.html") {
                    window.location.href = "/index.html";
                }
            }
            throw err;
        }
        return data;
    }

    function requireRole(allowedRoles) {
        const s = getSession();
        if (!s.token || !allowedRoles.includes(s.role)) {
            window.location.href = "/index.html";
            return null;
        }
        return s;
    }

    async function logout() {
        try {
            await request("/api/auth/logout", { method: "POST" });
        } catch (_) {}
        clearSession();
        window.location.href = "/index.html";
    }

    function esc(value) {
        if (value === null || value === undefined) return "";
        return String(value)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    function formatInr(amount) {
        const num = Number(amount || 0);
        return "INR " + num.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    }

    function formatDateTime(iso) {
        if (!iso) return "-";
        try {
            return new Date(iso).toLocaleString();
        } catch (_) {
            return iso;
        }
    }

    function showToast(message, isError = false) {
        let el = document.getElementById("dhms-toast");
        if (!el) {
            el = document.createElement("div");
            el.id = "dhms-toast";
            document.body.appendChild(el);
        }
        el.className = "toast-banner " + (isError ? "alert-error" : "alert-success");
        el.textContent = message;
        el.classList.remove("hidden");
        clearTimeout(el._timer);
        el._timer = setTimeout(() => el.classList.add("hidden"), 4200);
    }

    window.DHMS_API = {
        getSession,
        saveSession,
        clearSession,
        request,
        requireRole,
        logout,
        esc,
        formatInr,
        formatDateTime,
        showToast
    };
})();
