(function () {
    function renderBarChart(container, items, emptyText = "No records yet") {
        if (!container) return;
        if (!items || items.length === 0 || items.every(i => Number(i.value) === 0)) {
            container.innerHTML = `<div class="alert alert-info" style="margin:0;">${window.DHMS_API.esc(emptyText)}</div>`;
            return;
        }
        const max = Math.max(...items.map(i => Number(i.value || 0)), 1);
        const rows = items.map(item => {
            const val = Number(item.value || 0);
            const pct = Math.max(4, Math.round((val / max) * 100));
            const color = item.color || "#0284c7";
            return `
                <div style="margin-bottom:0.75rem;">
                    <div style="display:flex;justify-content:space-between;font-size:0.82rem;margin-bottom:0.25rem;">
                        <span style="color:#334155;font-weight:600;">${window.DHMS_API.esc(item.label)}</span>
                        <span style="color:#0f172a;font-weight:700;">${window.DHMS_API.esc(item.displayValue ?? String(val))}</span>
                    </div>
                    <div style="background:#e2e8f0;border-radius:999px;height:10px;overflow:hidden;">
                        <div style="width:${pct}%;background:${color};height:100%;border-radius:999px;"></div>
                    </div>
                </div>`;
        }).join("");
        container.innerHTML = rows;
    }

    function renderTrendLineChart(container, readings, emptyText = "No health readings recorded yet") {
        if (!container) return;
        if (!readings || readings.length === 0) {
            container.innerHTML = `<div class="alert alert-info" style="margin:0;">${window.DHMS_API.esc(emptyText)}</div>`;
            return;
        }
        const ordered = readings.slice(0, 15).reverse();
        const w = 520, h = 180, pad = 26;
        const hrs = ordered.map(r => Number(r.heartRate || 0));
        const spo2s = ordered.map(r => Number(r.spo2 || 0));
        const sbps = ordered.map(r => Number(r.systolicBp || 0));
        const allVals = [...hrs, ...spo2s, ...sbps];
        const minV = Math.min(...allVals, 40);
        const maxV = Math.max(...allVals, 160);
        const span = Math.max(1, maxV - minV);

        const toPoints = (arr) => arr.map((v, i) => {
            const x = ordered.length === 1 ? w / 2 : pad + (i * (w - pad * 2)) / (ordered.length - 1);
            const y = h - pad - ((v - minV) / span) * (h - pad * 2);
            return `${x.toFixed(1)},${y.toFixed(1)}`;
        }).join(" ");

        container.innerHTML = `
            <div style="display:flex;gap:1rem;font-size:0.78rem;margin-bottom:0.4rem;flex-wrap:wrap;">
                <span style="color:#0284c7;font-weight:700;">● Heart Rate (bpm)</span>
                <span style="color:#0d9488;font-weight:700;">● SpO2 (%)</span>
                <span style="color:#d97706;font-weight:700;">● Systolic BP (mmHg)</span>
            </div>
            <svg viewBox="0 0 ${w} ${h}" style="width:100%;height:auto;background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;">
                <line x1="${pad}" y1="${h - pad}" x2="${w - pad}" y2="${h - pad}" stroke="#cbd5e1" stroke-width="1"/>
                <polyline fill="none" stroke="#0284c7" stroke-width="2.5" points="${toPoints(hrs)}"/>
                <polyline fill="none" stroke="#0d9488" stroke-width="2.5" points="${toPoints(spo2s)}"/>
                <polyline fill="none" stroke="#d97706" stroke-width="2" stroke-dasharray="4 3" points="${toPoints(sbps)}"/>
            </svg>`;
    }

    window.DHMS_CHARTS = { renderBarChart, renderTrendLineChart };
})();
