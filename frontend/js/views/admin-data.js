// Вкладка «Данные»: экспорт выбранных сущностей в JSON и импорт из файла.

import { api } from '../api.js';
import { esc, toast, showError, busy, downloadBlob } from '../util.js';

const ENTITY_LABELS = {
  users: 'Пользователи',
  categories: 'Категории',
  events: 'События',
  requests: 'Заявки на участие',
  comments: 'Комментарии',
  compilations: 'Подборки',
};

export function dataTab(box) {
  box.innerHTML = `
    <div class="card pad">
      <h3>Экспорт в JSON</h3>
      <p class="muted small">Отметьте сущности. Для каждой можно экспортировать все записи или только выбранные.
        Связи между сущностями сохраняются по id.</p>
      <div class="checks entity-checks" id="entities">
        ${Object.entries(ENTITY_LABELS).map(([k, label]) =>
          `<label class="check"><input type="checkbox" name="entity" value="${k}"> ${label}</label>`).join('')}
      </div>
      <div id="selection"></div>
      <div class="actions"><button class="btn primary" id="export">Скачать JSON</button></div>
    </div>
    <div class="card pad">
      <h3>Импорт из JSON</h3>
      <p class="muted small">Загрузите файл, полученный экспортом. Дубликаты пропускаются,
        при ошибках в записях импорт отклоняется целиком — база не повреждается.</p>
      <form class="toolbar" id="import-form">
        <input type="file" name="file" accept=".json,application/json" required>
        <button class="btn primary">Импортировать</button>
      </form>
      <div id="import-result"></div>
    </div>`;

  const selection = box.querySelector('#selection');
  const blocks = new Map();

  box.querySelector('#entities').onchange = async (e) => {
    const entity = e.target.value;
    if (e.target.checked) {
      const block = document.createElement('div');
      block.className = 'card pad selection-block';
      block.dataset.entity = entity;
      block.innerHTML = `<div class="skeleton"></div>`;
      selection.appendChild(block);
      blocks.set(entity, block);
      try {
        const rows = await api.dataRecords(entity);
        block.innerHTML = `
          <div class="toolbar">
            <b>${esc(ENTITY_LABELS[entity])}</b>
            <label class="check"><input type="checkbox" data-all checked> Все записи (${rows.length})</label>
          </div>
          <div class="check-list tall">
            ${rows.length ? rows.map((r) =>
              `<label class="check"><input type="checkbox" name="rec" value="${r.id}"> ${esc(r.label)}</label>`).join('')
              : '<span class="muted">Записей нет</span>'}
          </div>`;
        block.querySelector('[data-all]').onchange = (ev) => {
          if (ev.target.checked) block.querySelectorAll('input[name=rec]').forEach((i) => { i.checked = false; });
        };
        block.querySelectorAll('input[name=rec]').forEach((i) => {
          i.onchange = () => { if (i.checked) block.querySelector('[data-all]').checked = false; };
        });
      } catch (err) {
        block.innerHTML = `<div class="empty">${esc(err.message)}</div>`;
      }
    } else {
      const block = blocks.get(entity);
      if (block) block.remove();
      blocks.delete(entity);
    }
  };

  box.querySelector('#export').onclick = async (e) => {
    const entities = [...box.querySelectorAll('input[name=entity]:checked')].map((i) => i.value);
    if (!entities.length) { toast('Отметьте хотя бы одну сущность', 'bad'); return; }
    const ids = {};
    for (const entity of entities) {
      const block = blocks.get(entity);
      if (!block || block.querySelector('[data-all]')?.checked) continue;
      const chosen = [...block.querySelectorAll('input[name=rec]:checked')].map((i) => Number(i.value));
      if (!chosen.length) {
        toast(`«${ENTITY_LABELS[entity]}»: отметьте записи или выберите «Все записи»`, 'bad');
        return;
      }
      ids[entity] = chosen;
    }
    await busy(e.target, async () => {
      try {
        const blob = await api.exportData({ entities, ids });
        downloadBlob(blob, 'ewm-data.json');
        toast('Экспорт готов — файл скачивается');
      } catch (err) { showError(err); }
    });
  };

  box.querySelector('#import-form').onsubmit = async (e) => {
    e.preventDefault();
    const file = e.target.elements.file.files[0];
    if (!file) { toast('Выберите JSON-файл', 'bad'); return; }
    const result = box.querySelector('#import-result');
    await busy(e.target.querySelector('button'), async () => {
      try {
        const res = await api.importData(file);
        const rows = Object.keys(ENTITY_LABELS)
          .filter((k) => res.imported[k] || res.skipped[k])
          .map((k) => `<tr><td>${ENTITY_LABELS[k]}</td><td>${res.imported[k] || 0}</td><td>${res.skipped[k] || 0}</td></tr>`);
        result.innerHTML = `
          <p class="ok-note">Импорт завершён успешно.</p>
          ${rows.length ? `<div class="table-wrap"><table class="table">
            <thead><tr><th>Сущность</th><th>Добавлено</th><th>Пропущено (дубликаты)</th></tr></thead>
            <tbody>${rows.join('')}</tbody></table></div>` : ''}`;
        toast('Импорт завершён');
        e.target.reset();
      } catch (err) {
        result.innerHTML = `
          <p class="bad-note">Импорт отклонён, данные не изменены:</p>
          <div class="import-errors">${esc(err.message).split('\n').map((l) => `<div>• ${l}</div>`).join('')}</div>`;
        showError(err);
      }
    });
  };
}
