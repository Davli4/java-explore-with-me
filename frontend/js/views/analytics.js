// Страница «Аналитика»: показатели и графики на основе данных базы.

import { api } from '../api.js';
import { esc, showError, EVENT_STATES, REQUEST_STATES } from '../util.js';
import { barChart, pieChart, lineChart } from '../charts.js';

const TOTAL_LABELS = {
  users: 'Пользователи',
  events: 'События',
  categories: 'Категории',
  compilations: 'Подборки',
  requests: 'Заявки',
  comments: 'Комментарии',
};

const pad = (n) => String(n).padStart(2, '0');
const fmt = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

export function analyticsView(root) {
  const today = new Date();
  const monthAgo = new Date(Date.now() - 30 * 24 * 3600 * 1000);
  root.innerHTML = `
    <h1>Аналитика</h1>
    <form class="toolbar" id="period" onsubmit="return false">
      <label class="inline">с <input type="date" name="start" value="${fmt(monthAgo)}"></label>
      <label class="inline">по <input type="date" name="end" value="${fmt(today)}"></label>
      <span class="muted small">Показатели «за период» считаются по дате создания событий и подачи заявок</span>
    </form>
    <div id="content"><div class="skeleton"></div></div>`;

  const form = root.querySelector('#period');
  const content = root.querySelector('#content');

  async function load() {
    const start = form.elements.start.value;
    const end = form.elements.end.value;
    if (start && end && start > end) {
      content.innerHTML = '<div class="empty">Начало периода должно быть раньше конца</div>';
      return;
    }
    content.innerHTML = '<div class="skeleton"></div>';
    let data;
    try {
      data = await api.analytics({
        rangeStart: start ? `${start} 00:00:00` : undefined,
        rangeEnd: end ? `${end} 23:59:59` : undefined,
      });
    } catch (err) {
      content.innerHTML = `<div class="empty">${esc(err.message)}</div>`;
      showError(err);
      return;
    }

    const a = data.attendance;
    content.innerHTML = `
      <div class="kpi-grid">
        ${Object.entries(TOTAL_LABELS).map(([k, label]) => `
          <div class="card pad kpi"><span class="kpi-value">${data.totals[k] ?? 0}</span><span class="muted small">${label} всего</span></div>`).join('')}
      </div>
      <div class="kpi-grid">
        <div class="card pad kpi"><span class="kpi-value">${data.eventsCreated}</span><span class="muted small">Событий создано за период</span></div>
        <div class="card pad kpi"><span class="kpi-value">${data.requestsCreated}</span><span class="muted small">Заявок подано за период</span></div>
        <div class="card pad kpi"><span class="kpi-value">${a.avgFillRate}%</span><span class="muted small">Средняя заполняемость событий с лимитом</span></div>
        <div class="card pad kpi"><span class="kpi-value">${a.confirmed}</span><span class="muted small">Подтверждённых заявок за период</span></div>
      </div>
      <div class="charts-grid">
        <div class="card pad chart-card" id="c-dynamics"></div>
        <div class="card pad chart-card" id="c-organizers"></div>
        <div class="card pad chart-card" id="c-participants"></div>
        <div class="card pad chart-card" id="c-popular"></div>
        <div class="card pad chart-card" id="c-states"></div>
        <div class="card pad chart-card" id="c-statuses"></div>
        <div class="card pad chart-card" id="c-categories"></div>
        <div class="card pad chart-card">
          <h3>Посещаемость за период</h3>
          ${data.requestsCreated ? `
            <dl class="facts">
              <dt>Подтверждено</dt><dd>${a.confirmed}</dd>
              <dt>Ожидает решения</dt><dd>${a.pending}</dd>
              <dt>Отклонено</dt><dd>${a.rejected}</dd>
              <dt>Отменено</dt><dd>${a.canceled}</dd>
            </dl>` : '<div class="empty small">Заявок за выбранный период нет</div>'}
        </div>
      </div>`;

    const q = (id) => content.querySelector(id);
    lineChart(q('#c-dynamics'), data.dynamics, 'Динамика по дням: новые события и заявки', [
      { key: 'events', label: 'События', color: '#1d4ed8' },
      { key: 'requests', label: 'Заявки', color: '#b45309' },
    ]);
    barChart(q('#c-organizers'), data.topOrganizers, 'Активные организаторы — событий за период');
    barChart(q('#c-participants'), data.topParticipants, 'Активные участники — заявок за период', '#b45309');
    barChart(q('#c-popular'),
      data.popularEvents.map((e) => ({ name: e.title, value: e.confirmedRequests })),
      'Востребованные события — подтверждённые заявки', '#166534');
    pieChart(q('#c-states'),
      data.eventsByState.map((n) => ({ name: EVENT_STATES[n.name]?.label || n.name, value: n.value })),
      'События за период по статусу');
    pieChart(q('#c-statuses'),
      data.requestsByStatus.map((n) => ({ name: REQUEST_STATES[n.name]?.label || n.name, value: n.value })),
      'Заявки за период по статусу');
    pieChart(q('#c-categories'), data.eventsByCategory, 'События за период по категориям');
  }

  form.onchange = load;
  load();
}
