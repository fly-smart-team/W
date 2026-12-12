/**
 * Crew Watch 캘린더 피드 (Google Apps Script)
 *
 * 구글 캘린더에서 설명에 "#iflight"가 있는 일정을 읽어
 * 워치 앱이 쓰는 스케줄 JSON으로 바꿔서 내보냅니다.
 *
 * 설정 방법 (README의 "구글 캘린더 연동" 참고)
 *  1) script.google.com → 새 프로젝트 → 이 코드 붙여넣기
 *  2) 프로젝트 설정(톱니바퀴) → 스크립트 속성 → TOKEN 추가 (아무도 모를 긴 문자열)
 *  3) 함수 선택에서 testFeed 실행 → 캘린더 권한 허용 → 로그에서 결과 확인
 *  4) 배포 → 새 배포 → 웹 앱 / 실행: 나 / 액세스: 모든 사용자 → URL 복사
 *  5) 워치 앱 local.properties 에  calendar.url=웹앱URL?token=TOKEN값  추가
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
    CTS: 'Asia/Tokyo', OKA: 'Asia/Tokyo',
    PEK: 'Asia/Shanghai', PKX: 'Asia/Shanghai', PVG: 'Asia/Shanghai', CAN: 'Asia/Shanghai',
    SZX: 'Asia/Shanghai', TAO: 'Asia/Shanghai', SHE: 'Asia/Shanghai', DLC: 'Asia/Shanghai',
    HKG: 'Asia/Hong_Kong', MFM: 'Asia/Macau', TPE: 'Asia/Taipei', MNL: 'Asia/Manila',
    BKK: 'Asia/Bangkok', SGN: 'Asia/Ho_Chi_Minh', HAN: 'Asia/Ho_Chi_Minh', DAD: 'Asia/Ho_Chi_Minh',
    SIN: 'Asia/Singapore', KUL: 'Asia/Kuala_Lumpur', CGK: 'Asia/Jakarta', DPS: 'Asia/Makassar',
    LAX: 'America/Los_Angeles', SFO: 'America/Los_Angeles', SEA: 'America/Los_Angeles',
    JFK: 'America/New_York', IAD: 'America/New_York', ATL: 'America/New_York',
    ORD: 'America/Chicago', DFW: 'America/Chicago', HNL: 'Pacific/Honolulu', GUM: 'Pacific/Guam',
    LHR: 'Europe/London', CDG: 'Europe/Paris', FRA: 'Europe/Berlin', SYD: 'Australia/Sydney',
  },
};

function doGet(e) {
  const token = PropertiesService.getScriptProperties().getProperty('TOKEN');
  if (!token || !e || !e.parameter || e.parameter.token !== token) {
    return json_({ error: 'unauthorized' });
  }
  return json_(buildFeed_());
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
