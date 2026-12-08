// Проверка новых функций на живом стеке: node scripts/verify-features.js [http://localhost:8080]
// Перед запуском: docker compose up -d и node frontend/seed-demo.js (на чистой базе).

const API = (process.argv[2] || 'http://localhost:8080').replace(/\/$/, '');

let passed = 0;
let failed = 0;

function check(name, ok, details = '') {
  if (ok) { passed++; console.log(`  OK   ${name}`); }
  else { failed++; console.log(`  FAIL ${name}${details ? ' — ' + details : ''}`); }
}

async function call(method, path, body, raw = false) {
  const res = await fetch(API + path, {
    method,
    headers: body && !raw ? { 'Content-Type': 'application/json' } : {},
    body: raw ? body : body ? JSON.stringify(body) : undefined,
  });
  if (raw) return res;
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch { data = text; }
  return { status: res.status, data };
}

const pad = (n) => String(n).padStart(2, '0');
const apiDate = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`;

async function main() {
  console.log('Проверка на', API);

  console.log('\n[1] Экспорт JSON');
  const entities = ['users', 'categories', 'events', 'requests', 'comments', 'compilations'];
  const exp = await call('POST', '/admin/data/export', { entities });
  check('экспорт всех сущностей (200)', exp.status === 200, `status=${exp.status}`);
  const exported = exp.data;
  check('структура файла', exported.format === 'ewm-data' && exported.version === 1);
  for (const e of entities) check(`раздел ${e} непустой`, Array.isArray(exported[e]) && exported[e].length > 0);
  const ev0 = exported.events[0];
  check('связи события по id', typeof ev0.categoryId === 'number' && typeof ev0.initiatorId === 'number');

  const sel = await call('POST', '/admin/data/export', { entities: ['events'], ids: { events: [ev0.id] } });
  check('экспорт выбранной записи', sel.status === 200 && sel.data.events.length === 1 && sel.data.events[0].id === ev0.id);

  console.log('\n[2] Импорт JSON');
  const countsBefore = {};
  for (const [name, path] of [['users', '/admin/users?from=0&size=1000'], ['events', '/admin/events?from=0&size=1000']]) {
    countsBefore[name] = (await call('GET', path)).data.length;
  }

  const form1 = new FormData();
  form1.append('file', new Blob([JSON.stringify(exported)], { type: 'application/json' }), 'export.json');
  const imp1 = await call('POST', '/admin/data/import', form1, true);
  const imp1data = await imp1.json();
  check('повторный импорт того же файла (200)', imp1.status === 200, `status=${imp1.status}`);
  check('все записи пропущены как дубликаты',
    Object.values(imp1data.imported || {}).every((v) => v === 0) && (imp1data.skipped.users || 0) > 0);

  const broken = JSON.parse(JSON.stringify(exported));
  broken.events[0].state = 'WRONG';
  broken.events[0].eventDate = 'не дата';
  delete broken.events[1].title;
  const form2 = new FormData();
  form2.append('file', new Blob([JSON.stringify(broken)], { type: 'application/json' }), 'broken.json');
  const imp2 = await call('POST', '/admin/data/import', form2, true);
  const imp2data = await imp2.json();
  check('некорректный импорт отклонён (400)', imp2.status === 400, `status=${imp2.status}`);
  check('ошибки указывают записи и поля',
    typeof imp2data.message === 'string' && imp2data.message.includes('events[0].state')
    && imp2data.message.includes('events[0].eventDate') && imp2data.message.includes('events[1].title'),
    imp2data.message);

  const form3 = new FormData();
  form3.append('file', new Blob(['{не json'], { type: 'application/json' }), 'bad.json');
  const imp3 = await call('POST', '/admin/data/import', form3, true);
  check('битый JSON отклонён (400)', imp3.status === 400);

  const usersAfter = (await call('GET', '/admin/users?from=0&size=1000')).data.length;
  const eventsAfter = (await call('GET', '/admin/events?from=0&size=1000')).data.length;
  check('база не повреждена после ошибок', usersAfter === countsBefore.users && eventsAfter === countsBefore.events);

  const fresh = {
    format: 'ewm-data', version: 1,
    users: [{ id: 900, name: 'Тест Импорта', email: `import.test.${Date.now()}@mail.by` }],
    categories: [{ id: 910, name: 'Тест-категория ' + Date.now() }],
    events: [{
      id: 920, title: 'Событие из импорта ' + Date.now(),
      annotation: 'Анонс тестового события, достаточно длинный.',
      description: 'Описание тестового события, тоже достаточно длинное.',
      categoryId: 910, initiatorId: 900, eventDate: apiDate(new Date(Date.now() + 5 * 86400000)),
      location: { lat: 53.9, lon: 27.5 }, paid: false, participantLimit: 5,
      requestModeration: true, state: 'PENDING',
    }],
  };
  const form4 = new FormData();
  form4.append('file', new Blob([JSON.stringify(fresh)], { type: 'application/json' }), 'fresh.json');
  const imp4 = await call('POST', '/admin/data/import', form4, true);
  const imp4data = await imp4.json();
  check('импорт новых записей (200)', imp4.status === 200, JSON.stringify(imp4data));
  check('добавлены user/category/event', imp4data.imported.users === 1 && imp4data.imported.categories === 1 && imp4data.imported.events === 1);
  const newEvents = (await call('GET', '/admin/events?from=0&size=1000')).data;
  const imported = newEvents.find((e) => e.title === fresh.events[0].title);
  check('связи импортированного события верны',
    imported && imported.category.name === fresh.categories[0].name && imported.initiator.name === fresh.users[0].name);

  console.log('\n[3] Word-отчёты');
  for (const type of ['events', 'users', 'participation', 'categories']) {
    const res = await call('GET', `/admin/reports/${type}`, null, true);
    const buf = Buffer.from(await res.arrayBuffer());
    const ok = res.status === 200 && buf.length > 2000 && buf.slice(0, 2).toString() === 'PK';
    check(`отчёт ${type}.docx скачивается и является ZIP/DOCX`, ok, `status=${res.status} size=${buf.length}`);
    const cd = res.headers.get('content-disposition') || '';
    check(`content-disposition для ${type}`, cd.includes('attachment') && cd.includes('.docx'));
  }
  const future = apiDate(new Date(Date.now() + 365 * 86400000));
  const periodRes = await call('GET', `/admin/reports/events?rangeStart=${encodeURIComponent(future)}`, null, true);
  check('отчёт с периодом (200)', periodRes.status === 200);
  const badPeriod = await call('GET', '/admin/reports/events?rangeStart=2027-01-01%2000:00:00&rangeEnd=2026-01-01%2000:00:00');
  check('перевёрнутый период отклонён (400)', badPeriod.status === 400);

  console.log('\n[4] Аналитика');
  const an = await call('GET', '/admin/analytics');
  check('аналитика доступна (200)', an.status === 200);
  const a = an.data;
  const usersTotal = (await call('GET', '/admin/users?from=0&size=1000')).data.length;
  const eventsTotal = (await call('GET', '/admin/events?from=0&size=1000')).data.length;
  check('totals.users совпадает с базой', a.totals.users === usersTotal, `${a.totals.users} vs ${usersTotal}`);
  check('totals.events совпадает с базой', a.totals.events === eventsTotal, `${a.totals.events} vs ${eventsTotal}`);
  check('есть динамика по дням', Array.isArray(a.dynamics));
  check('есть разбивка по статусам', Array.isArray(a.eventsByState) && Array.isArray(a.requestsByStatus));
  check('есть топ организаторов и участников', Array.isArray(a.topOrganizers) && Array.isArray(a.topParticipants));
  check('посещаемость считается', a.attendance && typeof a.attendance.avgFillRate === 'number');
  const sumStates = a.eventsByState.reduce((s, x) => s + x.value, 0);
  check('eventsCreated = сумма по статусам', a.eventsCreated === sumStates);

  const tomorrow = apiDate(new Date(Date.now() + 86400000));
  const afterTomorrow = apiDate(new Date(Date.now() + 2 * 86400000));
  const narrow = await call('GET', `/admin/analytics?rangeStart=${encodeURIComponent(tomorrow)}&rangeEnd=${encodeURIComponent(afterTomorrow)}`);
  check('будущий период даёт нулевую активность', narrow.status === 200 && narrow.data.eventsCreated === 0 && narrow.data.requestsCreated === 0);

  console.log('\n[5] Авторизация и восстановление пароля');
  const email = `restore.test.${Date.now()}@mail.by`;
  const created = await call('POST', '/admin/users', { name: 'Тест Пароля', email, password: 'old-password-1' });
  check('регистрация с паролем (201)', created.status === 201, `status=${created.status}`);
  check('hasPassword=true в ответе', created.data.hasPassword === true);
  check('хеш пароля не возвращается', !('passwordHash' in created.data) && !('password' in created.data));

  const loginOk = await call('POST', '/auth/login', { email, password: 'old-password-1' });
  check('вход с верным паролем (200)', loginOk.status === 200 && loginOk.data.email === email);
  const loginBad = await call('POST', '/auth/login', { email, password: 'wrong-password' });
  check('вход с неверным паролем (400)', loginBad.status === 400);

  const forgotKnown = await call('POST', '/auth/forgot-password', { email });
  check('запрос восстановления (200)', forgotKnown.status === 200);
  const forgotUnknown = await call('POST', '/auth/forgot-password', { email: 'no.such.user@mail.by' });
  check('неизвестный email — тот же ответ (200)', forgotUnknown.status === 200
    && forgotUnknown.data.message === forgotKnown.data.message);
  const forgotAgain = await call('POST', '/auth/forgot-password', { email });
  check('частые запросы ограничены (409)', forgotAgain.status === 409, `status=${forgotAgain.status}`);

  const badToken = await call('POST', '/auth/reset-password', { token: 'fake-token', password: 'new-password-1' });
  check('поддельный токен отклонён (400)', badToken.status === 400);
  const shortPass = await call('POST', '/auth/reset-password', { token: 'fake-token', password: 'short' });
  check('короткий пароль отклонён (400)', shortPass.status === 400);

  console.log(`\nИтог: ${passed} OK, ${failed} FAIL`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => { console.error('Скрипт упал:', e.message); process.exit(2); });
