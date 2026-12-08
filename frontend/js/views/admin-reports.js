// Вкладка «Отчёты»: формирование и скачивание DOCX-документов.

import { api } from '../api.js';
import { toast } from '../util.js';

const REPORTS = [
  ['events', 'Отчёт по событиям', 'Таблица событий с итогами по статусам, заявкам и просмотрам. Период — по дате события.'],
  ['participation', 'Отчёт об участии', 'Заявки на участие с итогами по статусам. Период — по дате подачи заявки.'],
  ['users', 'Отчёт по пользователям', 'Пользователи и их активность: созданные события и заявки. Все данные.'],
  ['categories', 'Отчёт по категориям', 'Категории и количество событий в них. Все данные.'],
];

export function reportsTab(box) {
  box.innerHTML = `
    <div class="card pad">
      <h3>Отчёты в формате Word (DOCX)</h3>
      <p class="muted small">Документ содержит заголовок, дату формирования, таблицы и итоговые показатели.
        Период применяется к отчётам по событиям и участию.</p>
      <div class="toolbar">
        <label class="inline">с <input type="date" id="rstart"></label>
        <label class="inline">по <input type="date" id="rend"></label>
      </div>
      <div class="table-wrap"><table class="table">
        <thead><tr><th>Отчёт</th><th>Содержимое</th><th></th></tr></thead>
        <tbody>
          ${REPORTS.map(([type, title, desc]) => `
            <tr>
              <td><b>${title}</b></td>
              <td class="muted small">${desc}</td>
              <td><button class="btn small primary" data-type="${type}">Скачать DOCX</button></td>
            </tr>`).join('')}
        </tbody>
      </table></div>
    </div>`;

  box.querySelector('tbody').onclick = (e) => {
    const btn = e.target.closest('[data-type]');
    if (!btn) return;
    const type = btn.dataset.type;
    const q = {};
    if (type === 'events' || type === 'participation') {
      const start = box.querySelector('#rstart').value;
      const end = box.querySelector('#rend').value;
      if (start && end && start > end) { toast('Начало периода должно быть раньше конца', 'bad'); return; }
      if (start) q.rangeStart = `${start} 00:00:00`;
      if (end) q.rangeEnd = `${end} 23:59:59`;
    }
    const a = document.createElement('a');
    a.href = api.reportUrl(type, q);
    a.download = `${type}-report.docx`;
    document.body.appendChild(a);
    a.click();
    a.remove();
    toast('Отчёт формируется — файл скачивается');
  };
}
