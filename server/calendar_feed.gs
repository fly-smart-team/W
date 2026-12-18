/**
 * Crew Watch 서버 (Google Apps Script) — 파일 2개: 이 Code.gs + upload.html
 *
 *  ① 로스터 업로드 페이지: 휴대폰에서 CWP 로스터 엑셀을 올리면 구글 캘린더에 비행 일정을 만들고 고침
 *     주소:  웹앱URL?token=TOKEN&page=upload
 *  ② 워치 피드: 캘린더의 "#iflight" 일정을 워치 앱이 쓰는 JSON으로 내보냄
 *     주소:  웹앱URL?token=TOKEN
 *
 * 설정 (처음 한 번) — README "구글 캘린더 연동" 참고
 *  1) script.google.com → 새 프로젝트 → Code.gs 에 이 파일, + → HTML → 이름 upload → upload.html 붙여넣기
 *  2) 프로젝트 설정 → 스크립트 속성 → TOKEN = 남이 모를 긴 문자열
 *  3) testFeed 실행 → 캘린더 권한 허용
 *  4) 배포 → 새 배포 → 웹 앱 / 실행: 나 / 액세스: 모든 사용자 → URL 복사
 *  5) 워치 앱 local.properties:  calendar.url=웹앱URL?token=TOKEN
 */

const CFG = {
  TAG: '#iflight',
  DAYS_BACK: 1,
  DAYS_AHEAD: 21,
  HOME_TZ: 'Asia/Seoul',
  HOME_BASES: ['ICN', 'GMP'],
  // 공항별 시간대 (없는 공항은 HOME_TZ로 계산)
  AIRPORT_TZ: {
    ICN: 'Asia/Seoul', GMP: 'Asia/Seoul', CJU: 'Asia/Seoul', PUS: 'Asia/Seoul', RSU: 'Asia/Seoul',
    CJJ: 'Asia/Seoul', TAE: 'Asia/Seoul', KWJ: 'Asia/Seoul', USN: 'Asia/Seoul', MWX: 'Asia/Seoul',
    NRT: 'Asia/Tokyo', HND: 'Asia/Tokyo', KIX: 'Asia/Tokyo', NGO: 'Asia/Tokyo', FUK: 'Asia/Tokyo',
    CTS: 'Asia/Tokyo', OKA: 'Asia/Tokyo', SDJ: 'Asia/Tokyo', KMQ: 'Asia/Tokyo', KOJ: 'Asia/Tokyo',
    NGS: 'Asia/Tokyo', KMJ: 'Asia/Tokyo', AOJ: 'Asia/Tokyo', OKJ: 'Asia/Tokyo', TAK: 'Asia/Tokyo',
    PEK: 'Asia/Shanghai', PKX: 'Asia/Shanghai', PVG: 'Asia/Shanghai', CAN: 'Asia/Shanghai',
    SZX: 'Asia/Shanghai', TAO: 'Asia/Shanghai', SHE: 'Asia/Shanghai', DLC: 'Asia/Shanghai',
    HKG: 'Asia/Hong_Kong', MFM: 'Asia/Macau', TPE: 'Asia/Taipei', MNL: 'Asia/Manila',
    TSN: 'Asia/Shanghai', XIY: 'Asia/Shanghai', CTU: 'Asia/Shanghai', TFU: 'Asia/Shanghai', YNJ: 'Asia/Shanghai',
    ULN: 'Asia/Ulaanbaatar', UBN: 'Asia/Ulaanbaatar', VVO: 'Asia/Vladivostok', KHH: 'Asia/Taipei', RMQ: 'Asia/Taipei',
    BKK: 'Asia/Bangkok', CNX: 'Asia/Bangkok', HKT: 'Asia/Bangkok', CXR: 'Asia/Ho_Chi_Minh', PQC: 'Asia/Ho_Chi_Minh',
    CEB: 'Asia/Manila', CRK: 'Asia/Manila', BKI: 'Asia/Kuching', SPN: 'Pacific/Saipan', ROR: 'Pacific/Palau', SGN: 'Asia/Ho_Chi_Minh', HAN: 'Asia/Ho_Chi_Minh', DAD: 'Asia/Ho_Chi_Minh',
    SIN: 'Asia/Singapore', KUL: 'Asia/Kuala_Lumpur', CGK: 'Asia/Jakarta', DPS: 'Asia/Makassar',
    LAX: 'America/Los_Angeles', SFO: 'America/Los_Angeles', SEA: 'America/Los_Angeles',
    JFK: 'America/New_York', IAD: 'America/New_York', ATL: 'America/New_York',
    ORD: 'America/Chicago', DFW: 'America/Chicago', HNL: 'Pacific/Honolulu', GUM: 'Pacific/Guam',
    LHR: 'Europe/London', CDG: 'Europe/Paris', FRA: 'Europe/Berlin', SYD: 'Australia/Sydney',
  },
};

function doGet(e) {
  const p = (e && e.parameter) || {};
  if (!tokenOk_(p.token)) return json_({ error: 'unauthorized' });
  if (p.page === 'upload') {
    const t = HtmlService.createTemplateFromFile('upload');
    t.token = p.token;
    return t.evaluate()
      .setTitle('Crew Watch 스케줄 올리기')
      .addMetaTag('viewport', 'width=device-width, initial-scale=1');
  }
  return json_(buildFeed_());
}

function tokenOk_(t) {
  const token = PropertiesService.getScriptProperties().getProperty('TOKEN');
  return !!token && t === token;
}

/** 편집기에서 실행해 결과를 확인하는 용도 */
function testFeed() {
  Logger.log(JSON.stringify(buildFeed_(), null, 2));
}

function buildFeed_() {
  const now = new Date();
  const from = new Date(now.getTime() - CFG.DAYS_BACK * 86400000);
  const to = new Date(now.getTime() + CFG.DAYS_AHEAD * 86400000);
  const events = CalendarApp.getDefaultCalendar().getEvents(from, to)
    .filter(ev => (ev.getDescription() || '').indexOf(CFG.TAG) >= 0);

  const duties = [];
  events.forEach(ev => {
    const d = toDuty_(ev);
    if (d) duties.push(d);
  });
  duties.sort((a, b) => (a.date + (a.showup || a.start || '')).localeCompare(b.date + (b.showup || b.start || '')));
  addLayovers_(duties);
  duties.sort((a, b) => (a.date + (a.showup || a.start || '')).localeCompare(b.date + (b.showup || b.start || '')));

  return { source: 'Google Calendar ' + CFG.TAG, generated: iso_(now), duties: duties };
}

function toDuty_(ev) {
  const title = ev.getTitle() || '';
  const desc = ev.getDescription() || '';
  const text = title + '\n' + desc;

  if (ev.isAllDayEvent()) {
    const date = Utilities.formatDate(ev.getAllDayStartDate(), CFG.HOME_TZ, 'yyyy-MM-dd');
    if (/RSV|RESERVE|리저브/i.test(text)) {
      const s = Utilities.parseDate(date + ' 00:00', CFG.HOME_TZ, 'yyyy-MM-dd HH:mm');
      return { type: 'RESERVE', date: date, start: iso_(s), end: iso_(new Date(s.getTime() + 86400000 - 60000)), note: title };
    }
    return { type: 'OFF', date: date, note: title };
  }

  const start = ev.getStartTime();
  const end = ev.getEndTime();
  const date = Utilities.formatDate(start, CFG.HOME_TZ, 'yyyy-MM-dd');

  const legs = parseLegs_(desc, start);
  if (legs.length > 0) {
    const acft = (desc.match(/기종\s+(\S+)/) || [])[1] || '';
    legs.forEach(l => { l.acft = acft; });
    return { type: 'FLIGHT', date: date, showup: iso_(start), legs: legs, note: title };
  }

  if (/STBY|SBY|스탠바이|대기/i.test(text)) {
    const company = /회사|A_STBY|AP_STBY|APT_STBY|공항/i.test(text);
    const place = (ev.getLocation() || '').trim();
    return { type: company ? 'COMPANY_SBY' : 'HOME_SBY', date: date, start: iso_(start), end: iso_(end), place: place, note: title };
  }
  if (/RSV|RESERVE|리저브/i.test(text)) {
    return { type: 'RESERVE', date: date, start: iso_(start), end: iso_(end), note: title };
  }
  return null;
}

/**
 * 설명의 구간 줄을 읽음. 예)
 *  • KE8731Z  GMP 08:25 → RSU 09:25
 *  • 12/14 KE357Z  ICN 21:00 → CAN 12/15 00:05   (시각은 각 공항 현지시각)
 */
function parseLegs_(desc, showup) {
  const re = /^\s*[•\-*]?\s*(?:(\d{1,2})\/(\d{1,2})\s+)?([A-Z0-9]{2}\d{1,4}[A-Z]?)\s+([A-Z]{3})\s+(\d{1,2}):(\d{2})\s*(?:→|->)\s*([A-Z]{3})\s+(?:(\d{1,2})\/(\d{1,2})\s+)?(\d{1,2}):(\d{2})/;
  const year = Number(Utilities.formatDate(showup, CFG.HOME_TZ, 'yyyy'));
  const month = Number(Utilities.formatDate(showup, CFG.HOME_TZ, 'M'));
  let lastDate = Utilities.formatDate(showup, CFG.HOME_TZ, 'yyyy-MM-dd');
  let prevArr = showup;
  const legs = [];

  desc.split('\n').forEach(line => {
    const m = line.match(re);
    if (!m) return;
    const dep = m[4], arr = m[7];
    const depTz = tz_(dep), arrTz = tz_(arr);

    let depDate = m[1] ? ymd_(year, month, Number(m[1]), Number(m[2])) : lastDate;
    let std = at_(depDate, m[5], m[6], depTz);
    if (!m[1] && std.getTime() < prevArr.getTime()) std = new Date(std.getTime() + 86400000);

    let arrDate = m[8] ? ymd_(year, month, Number(m[8]), Number(m[9])) : Utilities.formatDate(std, depTz, 'yyyy-MM-dd');
    let sta = at_(arrDate, m[10], m[11], arrTz);
    if (!m[8] && sta.getTime() < std.getTime()) sta = new Date(sta.getTime() + 86400000);

    legs.push({ flt: m[3], dep: dep, arr: arr, std: iso_(std), sta: iso_(sta) });
    prevArr = sta;
    lastDate = Utilities.formatDate(sta, arrTz, 'yyyy-MM-dd');
  });
  return legs;
}

/** 외항에서 다음 비행 사이 날짜를 레이오버로 채움 */
function addLayovers_(duties) {
  const flights = duties.filter(d => d.type === 'FLIGHT');
  const used = {};
  duties.forEach(d => { used[d.date] = true; });
  for (let i = 0; i < flights.length - 1; i++) {
    const a = flights[i], b = flights[i + 1];
    const place = a.legs[a.legs.length - 1].arr;
    if (CFG.HOME_BASES.indexOf(place) >= 0 || b.legs[0].dep !== place) continue;
    let t = Utilities.parseDate(a.date, CFG.HOME_TZ, 'yyyy-MM-dd').getTime() + 86400000;
    const endT = Utilities.parseDate(b.date, CFG.HOME_TZ, 'yyyy-MM-dd').getTime();
    while (t < endT) {
      const ds = Utilities.formatDate(new Date(t), CFG.HOME_TZ, 'yyyy-MM-dd');
      if (!used[ds]) duties.push({ type: 'LAYOVER', date: ds, place: place });
      t += 86400000;
    }
  }
}

function tz_(apt) { return CFG.AIRPORT_TZ[apt] || CFG.HOME_TZ; }

function ymd_(year, baseMonth, m, d) {
  let y = year;
  if (baseMonth === 12 && m === 1) y = year + 1;
  if (baseMonth === 1 && m === 12) y = year - 1;
  return y + '-' + ('0' + m).slice(-2) + '-' + ('0' + d).slice(-2);
}

function at_(dateStr, hh, mm, tz) {
  return Utilities.parseDate(dateStr + ' ' + ('0' + hh).slice(-2) + ':' + mm, tz, 'yyyy-MM-dd HH:mm');
}

function iso_(d) { return Utilities.formatDate(d, 'UTC', "yyyy-MM-dd'T'HH:mm:ss'Z'"); }

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

/* =====================================================================
 *  로스터 업로드 → 구글 캘린더
 *  upload.html 이 엑셀을 읽어 보낸 구간(legs)을 근무 단위로 묶고,
 *  캘린더의 기존 #iflight 일정과 비교해 만들기/고치기/그대로를 정합니다.
 * ===================================================================== */

const DOMESTIC = ['ICN', 'GMP', 'CJU', 'PUS', 'CJJ', 'TAE', 'KWJ', 'RSU', 'USN', 'MWX', 'YNY', 'KPO', 'HIN', 'KUV', 'WJU'];
const GROUP_GAP_HOURS = 6;   // 앞 구간 도착 ~ 다음 구간 출발이 이 시간 이내면 같은 근무
const DEFAULT_SU = { dom: 60, intlIcn: 95, intlGmp: 95, out: 80 };

/** 미리보기: 캘린더를 바꾸지 않음 */
function previewRoster(token, payload) {
  if (!tokenOk_(token)) throw new Error('unauthorized');
  return publicPlan_(planRoster_(payload));
}

/** 캘린더에 반영 */
function applyRoster(token, payload) {
  if (!tokenOk_(token)) throw new Error('unauthorized');
  const plan = planRoster_(payload);
  const cal = CalendarApp.getDefaultCalendar();
  const done = { create: 0, update: 0, same: 0, delete: 0 };
  plan.items.forEach(it => {
    if (it.action === 'create') {
      const ev = cal.createEvent(it.title, it.start, it.end, { description: it.desc, location: it.location });
      ev.setColor('4');
      done.create++;
    } else if (it.action === 'update') {
      it.event.setTitle(it.title);
      it.event.setTime(it.start, it.end);
      it.event.setDescription(it.desc);
      it.event.setLocation(it.location);
      done.update++;
    } else if (it.action === 'missing' && payload.options && payload.options.deleteMissing) {
      it.event.deleteEvent();
      done.delete++;
    } else if (it.action === 'same') {
      done.same++;
    }
  });
  return done;
}

function planRoster_(payload) {
  const su = Object.assign({}, DEFAULT_SU, (payload.options || {}).su || {});
  const legs = (payload.legs || []).map(l => {
    const std = parseLocal_(l.std, tz_(l.dep));
    const sta = parseLocal_(l.sta, tz_(l.arr));
    return { flt: l.flt, dep: l.dep, arr: l.arr, std: std, sta: sta, acft: l.acft || '', fo: l.fo || '', stdRaw: l.std, staRaw: l.sta };
  }).filter(l => l.std && l.sta).sort((a, b) => a.std - b.std);

  // 근무 단위로 묶기
  const duties = [];
  legs.forEach(l => {
    const cur = duties[duties.length - 1];
    const prev = cur && cur.legs[cur.legs.length - 1];
    if (prev && prev.arr === l.dep && (l.std - prev.sta) <= GROUP_GAP_HOURS * 3600000) cur.legs.push(l);
    else duties.push({ legs: [l] });
  });
  duties.forEach(d => {
    const first = d.legs[0], last = d.legs[d.legs.length - 1];
    d.reportMin = reportMin_(d.legs, su);
    d.showup = new Date(first.std.getTime() - d.reportMin * 60000);
    d.end = last.sta;
    d.date = Utilities.formatDate(d.showup, CFG.HOME_TZ, 'yyyy-MM-dd');
    d.key = d.date + ':' + first.flt;
    d.title = first.arr + ' ' + Utilities.formatDate(d.showup, tz_(first.dep), 'HH:mm');
    d.location = [first.dep].concat(d.legs.map(x => x.arr)).join(' - ');
    d.desc = dutyDesc_(d);
  });

  // 기존 캘린더 일정
  const items = [];
  if (duties.length === 0) return { items: items, range: null };
  const from = new Date(duties[0].showup.getTime() - 86400000);
  const to = new Date(duties[duties.length - 1].end.getTime() + 86400000);
  const existing = {};
  CalendarApp.getDefaultCalendar().getEvents(from, to).forEach(ev => {
    const desc = ev.getDescription() || '';
    if (desc.indexOf(CFG.TAG) < 0 || ev.isAllDayEvent()) return;
    const legs0 = parseLegs_(desc, ev.getStartTime());
    if (legs0.length === 0) return;
    const key = Utilities.formatDate(ev.getStartTime(), CFG.HOME_TZ, 'yyyy-MM-dd') + ':' + legs0[0].flt;
    existing[key] = ev;
  });

  const used = {};
  duties.forEach(d => {
    const ev = existing[d.key];
    let action = 'create';
    if (ev) {
      used[d.key] = true;
      const same = ev.getStartTime().getTime() === d.showup.getTime() && ev.getEndTime().getTime() === d.end.getTime()
        && (ev.getDescription() || '') === d.desc && ev.getTitle() === d.title;
      action = same ? 'same' : 'update';
    }
    items.push({ action: action, event: ev, title: d.title, start: d.showup, end: d.end, desc: d.desc,
      location: d.location, duty: d });
  });

  // 로스터 기간 안인데 로스터에 없는 "앞으로의" 비행 일정 → 삭제 후보 (지난 일정은 건드리지 않음)
  const rFrom = new Date(Math.max(duties[0].showup.getTime(), Date.now())), rTo = duties[duties.length - 1].end;
  Object.keys(existing).forEach(k => {
    if (used[k]) return;
    const ev = existing[k];
    if (ev.getStartTime() >= rFrom && ev.getStartTime() <= rTo) {
      items.push({ action: 'missing', event: ev, title: ev.getTitle(), start: ev.getStartTime(), end: ev.getEndTime() });
    }
  });
  items.sort((a, b) => a.start - b.start);
  return { items: items };
}

/** 쇼업까지 몇 분 전인지 (국내선 / ICN 국제선 / GMP 국제선 / 외항 출발) */
function reportMin_(legs, su) {
  const dep = legs[0].dep;
  const intl = legs.some(l => DOMESTIC.indexOf(l.dep) < 0 || DOMESTIC.indexOf(l.arr) < 0);
  if (DOMESTIC.indexOf(dep) < 0) return su.out;
  if (!intl) return su.dom;
  return dep === 'GMP' ? su.intlGmp : su.intlIcn;
}

function dutyDesc_(d) {
  const first = d.legs[0], last = d.legs[d.legs.length - 1];
  const kst = x => Utilities.formatDate(x, CFG.HOME_TZ, 'HH:mm');
  const md = (x, tz) => Utilities.formatDate(x, tz, 'M/d');
  const hm = (x, tz) => Utilities.formatDate(x, tz, 'HH:mm');
  const lines = [];
  lines.push('SU ' + hm(d.showup, tz_(first.dep)) + ' ' + first.dep + ' → 마지막 도착 ' + md(last.sta, CFG.HOME_TZ) + ' ' + kst(last.sta) + ' (KST)');
  lines.push('');
  d.legs.forEach(l => {
    lines.push('• ' + md(l.std, tz_(l.dep)) + ' ' + l.flt + '  ' + l.dep + ' ' + hm(l.std, tz_(l.dep)) +
      ' → ' + l.arr + ' ' + md(l.sta, tz_(l.arr)) + ' ' + hm(l.sta, tz_(l.arr)));
  });
  const foreign = d.legs.some(l => tz_(l.dep) !== CFG.HOME_TZ || tz_(l.arr) !== CFG.HOME_TZ);
  if (foreign) lines.push('※ 시각은 각 공항 현지시각');
  const acft = first.acft ? '기종 ' + first.acft : '';
  const fo = first.fo ? 'FO ' + first.fo : '';
  if (acft || fo) lines.push([acft, fo].filter(Boolean).join(' · '));
  lines.push('쇼업 = STD ' + d.reportMin + '분 전 (로스터 업로드)');
  lines.push('');
  lines.push(CFG.TAG);
  return lines.join('\n');
}

/** "2026-12-14 21:00" 같은 현지시각 문자열 → Date */
function parseLocal_(s, tz) {
  const m = String(s || '').trim().match(/^(\d{4})-(\d{1,2})-(\d{1,2})[ T](\d{1,2}):(\d{2})/);
  if (!m) return null;
  return Utilities.parseDate(m[1] + '-' + ('0' + m[2]).slice(-2) + '-' + ('0' + m[3]).slice(-2) + ' ' +
    ('0' + m[4]).slice(-2) + ':' + m[5], tz, 'yyyy-MM-dd HH:mm');
}

/** 화면에 보낼 수 있는 형태로 (Date·CalendarEvent 제외) */
function publicPlan_(plan) {
  const fmt = x => Utilities.formatDate(x, CFG.HOME_TZ, 'M/d HH:mm');
  return plan.items.map(it => ({
    action: it.action,
    title: it.title,
    start: fmt(it.start),
    end: fmt(it.end),
    legs: it.duty ? it.duty.legs.map(l => l.flt + ' ' + l.dep + '-' + l.arr).join(', ') : '',
    report: it.duty ? it.duty.reportMin : null,
  }));
}

/** 웹 페이지에서 HTML 파일을 포함할 때 사용 */
function include_(name) { return HtmlService.createHtmlOutputFromFile(name).getContent(); }

/* =====================================================================
 *  일정 관리 (휴대폰에서 목록·수정·추가·삭제)
 * ===================================================================== */

const STBY_LABEL = { HOME_SBY: 'STBY', COMPANY_SBY: '회사대기', RESERVE: 'RSV' };

/** 다가오는 #iflight 일정 목록 (편집용 현지시각 포함) */
function listDuties(token) {
  if (!tokenOk_(token)) throw new Error('unauthorized');
  const now = new Date();
  const from = new Date(now.getTime() - 12 * 3600000);
  const to = new Date(now.getTime() + 45 * 86400000);
  const out = [];
  CalendarApp.getDefaultCalendar().getEvents(from, to).forEach(ev => {
    if ((ev.getDescription() || '').indexOf(CFG.TAG) < 0) return;
    const d = toDuty_(ev);
    if (!d) return;
    const item = { id: ev.getId(), type: d.type, date: d.date, title: ev.getTitle(), place: d.place || '', note: d.note || '' };
    if (d.type === 'FLIGHT') {
      const first = d.legs[0];
      item.showup = Utilities.formatDate(new Date(d.showup), tz_(first.dep), 'HH:mm');
      item.acft = d.legs[0].acft || '';
      item.legs = d.legs.map(l => ({
        flt: l.flt, dep: l.dep, arr: l.arr,
        stdDate: Utilities.formatDate(new Date(l.std), tz_(l.dep), 'yyyy-MM-dd'),
        stdTime: Utilities.formatDate(new Date(l.std), tz_(l.dep), 'HH:mm'),
        staDate: Utilities.formatDate(new Date(l.sta), tz_(l.arr), 'yyyy-MM-dd'),
        staTime: Utilities.formatDate(new Date(l.sta), tz_(l.arr), 'HH:mm'),
      }));
      item.summary = d.legs.map(l => l.flt + ' ' + l.dep + '-' + l.arr).join(', ');
    } else if (d.start) {
      item.start = Utilities.formatDate(new Date(d.start), CFG.HOME_TZ, 'HH:mm');
      item.end = Utilities.formatDate(new Date(d.end), CFG.HOME_TZ, 'HH:mm');
      item.summary = item.start + '–' + item.end + (item.place ? ' · ' + item.place : '');
    } else {
      item.summary = ev.getTitle();
    }
    out.push(item);
  });
  out.sort((a, b) => (a.date + (a.showup || a.start || '')).localeCompare(b.date + (b.showup || b.start || '')));
  return out;
}

/**
 * 일정 저장 (id 있으면 수정, 없으면 추가)
 *  FLIGHT:      { type, date, legs:[{flt,dep,stdDate,stdTime,arr,staDate,staTime}], showup:'HH:mm'|'' , acft }
 *  HOME_SBY 등: { type, date, start:'HH:mm', end:'HH:mm', place }
 *  OFF:         { type, date, note }
 */
function saveDuty(token, x) {
  if (!tokenOk_(token)) throw new Error('unauthorized');
  const cal = CalendarApp.getDefaultCalendar();
  const built = buildManual_(x);
  let ev = x.id ? cal.getEventById(x.id) : null;
  if (ev && ev.isAllDayEvent() !== built.allDay) { ev.deleteEvent(); ev = null; }
  if (ev) {
    ev.setTitle(built.title);
    if (built.allDay) ev.setAllDayDate(built.start); else ev.setTime(built.start, built.end);
    ev.setDescription(built.desc);
    ev.setLocation(built.location || '');
  } else {
    ev = built.allDay
      ? cal.createAllDayEvent(built.title, built.start, { description: built.desc })
      : cal.createEvent(built.title, built.start, built.end, { description: built.desc, location: built.location || '' });
    ev.setColor(built.color);
  }
  return { ok: true, id: ev.getId() };
}

function deleteDuty(token, id) {
  if (!tokenOk_(token)) throw new Error('unauthorized');
  const ev = CalendarApp.getDefaultCalendar().getEventById(id);
  if (!ev) throw new Error('일정을 찾지 못했습니다');
  if ((ev.getDescription() || '').indexOf(CFG.TAG) < 0) throw new Error('Crew Watch 일정이 아닙니다');
  ev.deleteEvent();
  return { ok: true };
}

function buildManual_(x) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(x.date || '')) throw new Error('날짜를 확인하세요');

  if (x.type === 'OFF') {
    const day = Utilities.parseDate(x.date + ' 00:00', CFG.HOME_TZ, 'yyyy-MM-dd HH:mm');
    const title = (x.note || 'OFF').trim();
    return { allDay: true, title: title, start: day, desc: title + '\n\n' + CFG.TAG, color: '2' };
  }

  if (x.type === 'FLIGHT') {
    const legs = (x.legs || []).filter(l => l.flt && l.dep && l.arr).map(l => {
      const flt = String(l.flt).trim().toUpperCase().replace(/\s+/g, '');
      const dep = String(l.dep).trim().toUpperCase(), arr = String(l.arr).trim().toUpperCase();
      const std = parseLocal_((l.stdDate || x.date) + ' ' + l.stdTime, tz_(dep));
      let sta = parseLocal_((l.staDate || l.stdDate || x.date) + ' ' + l.staTime, tz_(arr));
      if (!std || !sta) throw new Error(flt + ' 시각을 확인하세요');
      if (!l.staDate && sta < std) sta = new Date(sta.getTime() + 86400000);
      return { flt: flt, dep: dep, arr: arr, std: std, sta: sta, acft: (x.acft || '').trim().toUpperCase(), fo: '' };
    }).sort((a, b) => a.std - b.std);
    if (legs.length === 0) throw new Error('구간을 하나 이상 입력하세요');
    const first = legs[0], last = legs[legs.length - 1];
    let showup, reportMin;
    if (/^\d{1,2}:\d{2}$/.test(x.showup || '')) {
      const stdDay = Utilities.formatDate(first.std, tz_(first.dep), 'yyyy-MM-dd');
      showup = parseLocal_(stdDay + ' ' + x.showup, tz_(first.dep));
      if (showup > first.std) showup = new Date(showup.getTime() - 86400000);
      reportMin = Math.round((first.std - showup) / 60000);
    } else {
      reportMin = reportMin_(legs, DEFAULT_SU);
      showup = new Date(first.std.getTime() - reportMin * 60000);
    }
    const d = { legs: legs, showup: showup, end: last.sta, reportMin: reportMin };
    const desc = dutyDesc_(d).replace('(로스터 업로드)', '(직접 입력)');
    return {
      allDay: false,
      title: first.arr + ' ' + Utilities.formatDate(showup, tz_(first.dep), 'HH:mm'),
      start: showup, end: last.sta, desc: desc,
      location: [first.dep].concat(legs.map(l => l.arr)).join(' - '), color: '4',
    };
  }

  // 홈 스탠바이 / 회사 대기 / 리저브
  const label = STBY_LABEL[x.type];
  if (!label) throw new Error('알 수 없는 종류: ' + x.type);
  const start = parseLocal_(x.date + ' ' + x.start, CFG.HOME_TZ);
  let end = parseLocal_(x.date + ' ' + x.end, CFG.HOME_TZ);
  if (!start || !end) throw new Error('시작·종료 시각을 확인하세요');
  if (end <= start) end = new Date(end.getTime() + 86400000);
  const place = (x.place || (x.type === 'COMPANY_SBY' ? '회사' : 'ICN')).trim();
  const kind = { HOME_SBY: '홈 스탠바이', COMPANY_SBY: '회사 대기', RESERVE: '리저브' }[x.type];
  const hm = t => Utilities.formatDate(t, CFG.HOME_TZ, 'HH:mm');
  return {
    allDay: false,
    title: label + ' ' + hm(start),
    start: start, end: end,
    desc: label + ' ' + place + ' ' + hm(start) + '–' + hm(end) + ' · ' + kind + '\n\n' + CFG.TAG,
    location: place, color: '5',
  };
}
