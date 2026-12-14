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
            const pct = val <= 0 ? 0 : Math.max(3, Math.round((val / max) * 100));
            const color = item.color || "#0284c7";
            return `
                <div style="margin-bottom:0.75rem;">
                    <div style="display:flex;justify-content:space-between;gap:0.5rem;font-size:0.82rem;margin-bottom:0.25rem;">
                        <span style="color:#334155;font-weight:600;">${window.DHMS_API.esc(item.label)}</span>
                        <span style="color:#0f172a;font-weight:700;">${window.DHMS_API.esc(item.displayValue ?? String(val))}</span>
                    </div>
                    <div style="background:#e2e8f0;border-radius:999px;height:10px;overflow:hidden;">
                        <div style="width:${pct}%;background:${color};height:100%;border-radius:999px;transition:width 0.2s ease;"></div>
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
        const w = 540, h = 200, padL = 42, padR = 20, padT = 18, padB = 30;
        const hrs = ordered.map(r => Number(r.heartRate || 0));
        const spo2s = ordered.map(r => Number(r.spo2 || 0));
        const sbps = ordered.map(r => Number(r.systolicBp || 0));
        const allVals = [...hrs, ...spo2s, ...sbps];
        const minV = Math.floor(Math.min(...allVals, 40) / 10) * 10;
        const maxV = Math.ceil(Math.max(...allVals, 160) / 10) * 10;
        const midV = Math.round((minV + maxV) / 2);
        const span = Math.max(1, maxV - minV);

        const coords = (arr) => arr.map((v, i) => {
            const x = ordered.length === 1 ? (padL + (w - padL - padR) / 2) : padL + (i * (w - padL - padR)) / (ordered.length - 1);
            const y = h - padB - ((v - minV) / span) * (h - padT - padB);
            return { x: Number(x.toFixed(1)), y: Number(y.toFixed(1)), v };
        });

        const hrPts = coords(hrs);
        const spo2Pts = coords(spo2s);
        const sbpPts = coords(sbps);
        const toPoly = pts => pts.map(p => `${p.x},${p.y}`).join(" ");
        const toDots = (pts, color, unit) => pts.map(p =>
            `<circle cx="${p.x}" cy="${p.y}" r="4" fill="${color}" stroke="#ffffff" stroke-width="1.5"><title>${p.v} ${unit}</title></circle>`
        ).join("");

        const yTop = padT;
        const yMid = padT + (h - padT - padB) / 2;
        const yBot = h - padB;
        const firstLbl = ordered[0].recordedAt ? new Date(ordered[0].recordedAt).toLocaleDateString() : "#1";
        const lastLbl = ordered[ordered.length - 1].recordedAt ? new Date(ordered[ordered.length - 1].recordedAt).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }) : "Latest";

        container.innerHTML = `
            <div style="display:flex;gap:1rem;font-size:0.78rem;margin-bottom:0.45rem;flex-wrap:wrap;">
                <span style="color:#0284c7;font-weight:700;">● Heart Rate (bpm)</span>
                <span style="color:#0d9488;font-weight:700;">● SpO2 (%)</span>
                <span style="color:#d97706;font-weight:700;">● Systolic BP (mmHg)</span>
            </div>
            <svg viewBox="0 0 ${w} ${h}" style="width:100%;height:auto;background:#f8fafc;border:1px solid #e2e8f0;border-radius:8px;">
                <line x1="${padL}" y1="${yTop}" x2="${w - padR}" y2="${yTop}" stroke="#e2e8f0" stroke-dasharray="3 3" stroke-width="1"/>
                <line x1="${padL}" y1="${yMid}" x2="${w - padR}" y2="${yMid}" stroke="#e2e8f0" stroke-dasharray="3 3" stroke-width="1"/>
                <line x1="${padL}" y1="${yBot}" x2="${w - padR}" y2="${yBot}" stroke="#cbd5e1" stroke-width="1"/>
                <line x1="${padL}" y1="${padT}" x2="${padL}" y2="${yBot}" stroke="#cbd5e1" stroke-width="1"/>
                <text x="${padL - 6}" y="${yTop + 4}" text-anchor="end" font-size="10" fill="#64748b">${maxV}</text>
                <text x="${padL - 6}" y="${yMid + 4}" text-anchor="end" font-size="10" fill="#64748b">${midV}</text>
                <text x="${padL - 6}" y="${yBot + 3}" text-anchor="end" font-size="10" fill="#64748b">${minV}</text>
                <text x="${padL}" y="${h - 8}" text-anchor="start" font-size="10" fill="#64748b">${window.DHMS_API.esc(firstLbl)}</text>
                <text x="${w - padR}" y="${h - 8}" text-anchor="end" font-size="10" fill="#64748b">${window.DHMS_API.esc(lastLbl)} (${ordered.length} pts)</text>
                ${ordered.length > 1 ? `<polyline fill="none" stroke="#0284c7" stroke-width="2.5" points="${toPoly(hrPts)}"/>` : ""}
                ${ordered.length > 1 ? `<polyline fill="none" stroke="#0d9488" stroke-width="2.5" points="${toPoly(spo2Pts)}"/>` : ""}
                ${ordered.length > 1 ? `<polyline fill="none" stroke="#d97706" stroke-width="2" stroke-dasharray="4 3" points="${toPoly(sbpPts)}"/>` : ""}
                ${toDots(hrPts, "#0284c7", "bpm")}
                ${toDots(spo2Pts, "#0d9488", "%")}
                ${toDots(sbpPts, "#d97706", "mmHg")}
            </svg>`;
    }

    window.DHMS_CHARTS = { renderBarChart, renderTrendLineChart };
})();
