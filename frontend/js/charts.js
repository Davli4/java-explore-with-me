// SVG/HTML-графики без внешних библиотек: столбчатые, круговые, линейные.

import { esc } from './util.js';

const COLORS = ['#1d4ed8', '#b45309', '#166534', '#7c3aed', '#be123c', '#0891b2'];

function emptyChart(el, title) {
  el.innerHTML = `<h3>${esc(title)}</h3><div class="empty small">Нет данных за выбранный период</div>`;
}

// Горизонтальные столбцы с прямыми подписями — для рейтингов и сравнений.
export function barChart(el, items, title, color = COLORS[0]) {
  if (!items || !items.length) { emptyChart(el, title); return; }
  const max = Math.max(...items.map((i) => i.value), 1);
  el.innerHTML = `
    <h3>${esc(title)}</h3>
    <div class="bars">
      ${items.map((i) => `
        <div class="bar-row">
          <span class="bar-label" title="${esc(i.name)}">${esc(i.name)}</span>
          <span class="bar-track"><span class="bar-fill" style="width:${Math.max(2, (i.value / max) * 100)}%;background:${color}"></span></span>
          <span class="bar-value">${i.value}</span>
        </div>`).join('')}
    </div>`;
}

// Круговая диаграмма (бублик) с легендой: название, значение и доля.
export function pieChart(el, items, title) {
  if (!items || !items.length || items.every((i) => !i.value)) { emptyChart(el, title); return; }
  const total = items.reduce((s, i) => s + i.value, 0);
  const r = 54;
  const c = 2 * Math.PI * r;
  let offset = 0;
  const segments = items.map((i, idx) => {
    const part = i.value / total;
    const seg = `<circle r="${r}" cx="70" cy="70" fill="none" stroke="${COLORS[idx % COLORS.length]}"
      stroke-width="26" stroke-dasharray="${part * c} ${c}" stroke-dashoffset="${-offset * c}"
      transform="rotate(-90 70 70)"><title>${esc(i.name)}: ${i.value}</title></circle>`;
    offset += part;
    return seg;
  }).join('');
  el.innerHTML = `
    <h3>${esc(title)}</h3>
    <div class="pie-wrap">
      <svg viewBox="0 0 140 140" class="pie" role="img" aria-label="${esc(title)}">
        ${segments}
        <text x="70" y="66" text-anchor="middle" class="pie-total">${total}</text>
        <text x="70" y="84" text-anchor="middle" class="pie-caption">всего</text>
      </svg>
      <ul class="legend">
        ${items.map((i, idx) => `
          <li><span class="swatch" style="background:${COLORS[idx % COLORS.length]}"></span>
            ${esc(i.name)} — <b>${i.value}</b> <span class="muted">(${Math.round((i.value / total) * 100)}%)</span></li>`).join('')}
      </ul>
    </div>`;
}

// Линейный график двух рядов по дням с сеткой и прямыми подписями на концах.
export function lineChart(el, points, title, series) {
  if (!points || !points.length) { emptyChart(el, title); return; }
  const W = 640;
  const H = 240;
  const pad = { l: 36, r: 90, t: 16, b: 28 };
  const max = Math.max(1, ...points.flatMap((p) => series.map((s) => p[s.key])));
  const x = (i) => pad.l + (points.length === 1 ? (W - pad.l - pad.r) / 2 : (i * (W - pad.l - pad.r)) / (points.length - 1));
  const y = (v) => H - pad.b - (v / max) * (H - pad.t - pad.b);

  const ticks = 4;
  const grid = Array.from({ length: ticks + 1 }, (_, i) => {
    const v = Math.round((max / ticks) * i);
    return `<line x1="${pad.l}" y1="${y(v)}" x2="${W - pad.r}" y2="${y(v)}" class="grid-line"/>
      <text x="${pad.l - 6}" y="${y(v) + 4}" text-anchor="end" class="axis-label">${v}</text>`;
  }).join('');

  const labelIdx = points.length <= 4 ? points.map((_, i) => i)
    : [0, Math.floor((points.length - 1) / 2), points.length - 1];
  const xLabels = labelIdx.map((i) => {
    const [, m, d] = points[i].date.split('-');
    return `<text x="${x(i)}" y="${H - 8}" text-anchor="middle" class="axis-label">${d}.${m}</text>`;
  }).join('');

  const lines = series.map((s) => {
    const coords = points.map((p, i) => `${x(i)},${y(p[s.key])}`).join(' ');
    const last = points[points.length - 1];
    const dots = points.map((p, i) =>
      `<circle cx="${x(i)}" cy="${y(p[s.key])}" r="3" fill="${s.color}"><title>${esc(p.date)}: ${p[s.key]}</title></circle>`).join('');
    return `<polyline points="${coords}" fill="none" stroke="${s.color}" stroke-width="2"/>${dots}
      <text x="${x(points.length - 1) + 8}" y="${y(last[s.key]) + 4}" class="series-label" fill="${s.color}">${esc(s.label)}: ${last[s.key]}</text>`;
  }).join('');

  el.innerHTML = `
    <h3>${esc(title)}</h3>
    <svg viewBox="0 0 ${W} ${H}" class="line-chart" role="img" aria-label="${esc(title)}">
      ${grid}${xLabels}${lines}
    </svg>
    <div class="line-legend">
      ${series.map((s) => `<span><span class="swatch" style="background:${s.color}"></span>${esc(s.label)}</span>`).join('')}
    </div>`;
}
