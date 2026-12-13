(function () {
    const STORAGE_KEY = "dhms_lang";
    const locales = {};
    const listeners = [];

    function getCurrentLanguage() {
        const saved = localStorage.getItem(STORAGE_KEY);
        return saved && locales[saved] ? saved : "en";
    }

    function registerLocale(code, nativeLabel, dictionary) {
        locales[code] = { label: nativeLabel, dict: dictionary };
    }

    function t(key, fallback) {
        const lang = getCurrentLanguage();
        const dict = locales[lang]?.dict || {};
        const enDict = locales.en?.dict || {};
        return dict[key] || enDict[key] || fallback || key;
    }

    function tError(errorCode, fallbackMessage) {
        if (errorCode) {
            const translated = t("err." + errorCode, "");
            if (translated) return translated;
        }
        return fallbackMessage || t("err.ERR_INTERNAL_SERVER", "An unexpected error occurred");
    }

    function tEnum(value) {
        if (!value) return "-";
        const key = "enum." + String(value).toUpperCase();
        return t(key, value);
    }

    function applyTranslations(root = document) {
        root.querySelectorAll("[data-i18n]").forEach(el => {
            const key = el.getAttribute("data-i18n");
            if (key) el.textContent = t(key, el.textContent);
        });
        root.querySelectorAll("[data-i18n-placeholder]").forEach(el => {
            const key = el.getAttribute("data-i18n-placeholder");
            if (key) el.setAttribute("placeholder", t(key, el.getAttribute("placeholder") || ""));
        });
        document.documentElement.lang = getCurrentLanguage();
    }

    async function setLanguage(lang, syncBackend = true) {
        if (!locales[lang]) return;
        localStorage.setItem(STORAGE_KEY, lang);
        document.querySelectorAll(".lang-select").forEach(sel => {
            sel.value = lang;
        });
        applyTranslations();
        listeners.forEach(fn => {
            try { fn(lang); } catch (_) {}
        });
        if (syncBackend && localStorage.getItem("dhms_token")) {
            try {
                await fetch("/api/auth/language", {
                    method: "PUT",
                    headers: {
                        "Content-Type": "application/json",
                        "Authorization": "Bearer " + localStorage.getItem("dhms_token")
                    },
                    body: JSON.stringify({ language: lang })
                });
            } catch (_) {}
        }
    }

    function mountLanguageSelector(selectorEl) {
        if (!selectorEl) return;
        selectorEl.innerHTML = "";
        Object.entries(locales).forEach(([code, meta]) => {
            const opt = document.createElement("option");
            opt.value = code;
            opt.textContent = meta.label;
            selectorEl.appendChild(opt);
        });
        selectorEl.value = getCurrentLanguage();
        selectorEl.addEventListener("change", e => setLanguage(e.target.value, true));
    }

    function onLanguageChange(fn) {
        listeners.push(fn);
    }

    window.DHMS_I18N = {
        registerLocale,
        getCurrentLanguage,
        setLanguage,
        t,
        tError,
        tEnum,
        applyTranslations,
        mountLanguageSelector,
        onLanguageChange
    };
})();
