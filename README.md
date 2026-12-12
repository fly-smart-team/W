# Crew Watch

갤럭시워치(Wear OS)용 승무원 스케줄 앱입니다. 오늘 비행과 출근 시간을 보여주고, 쇼업 전·출발 시각에 알람을 울립니다.

## 1차 버전에 들어 있는 것

- **오늘 화면:** 가운데 큰 현재 시각(현지 + UTC), 오늘 듀티, 쇼업·STD와 남은 시간, 다음 알람
- **듀티 종류:** 비행, 홈 스탠바이, 회사 대기, 리저브, 레이오버, OFF
- **아래로 스크롤:** 비행 계획 상세(구간·기종·블록타임), 다가오는 일정, 알람 설정
- **알람 2종**
  - 쇼업 전 알람: 전체 화면 + 소리 + 반복 진동, 스누즈/끄기 (기본 3시간 전, 30분~6시간)
  - 출발 알람: STD 정각 ~ 60분 전, 진동만 / 소리+진동 / 끄기
- **설정:** 개인별로 알람 시간 조정, 스탠바이·리저브 알람 켜기, 1분 후 테스트 알람
- **컴플리케이션 4종:** 다음 비행, 쇼업 시각, 출발(STD), 다음 알람 → 삼성 기본 워치페이스 칸에 넣을 수 있음

스케줄은 **구글 캘린더(#iflight)**에서 받아옵니다. 연동 전에는 `app/src/main/assets/schedule.json`, 그것도 없으면 샘플 스케줄을 씁니다. 전용 워치페이스(시안 A~F)는 다음 단계입니다.

## 빌드·설치 (맥)

1. Android Studio → **Clone Repository** → 이 저장소 주소 입력 → Clone
2. 처음 열면 Gradle 동기화가 자동으로 진행됩니다 (5~10분). 위쪽에 노란 막대로 SDK 설치를 묻으면 설치를 누르세요.
3. 워치를 무선 디버깅으로 연결합니다 (`adb connect IP:포트`).
4. 위쪽 기기 목록에서 워치를 고르고 ▶ 실행 버튼을 누릅니다.
5. 워치에 "Crew Watch" 앱이 설치되고 바로 열립니다. 처음에 알림 권한을 허용하세요.

### 확인 순서

- 앱 첫 화면이 보이는지
- 아래로 스크롤 → 알람 설정 → **테스트: 1분 후 알람 울리기** → 1분 뒤 알람 화면이 뜨는지
- 워치페이스 길게 누르기 → 꾸미기 → 칸 선택 → **Crew Watch** 항목(쇼업 시각 등)이 보이는지

## 구글 캘린더 연동

설명에 `#iflight`가 있는 캘린더 일정을 워치가 1시간마다 받아옵니다. 앱을 열 때와 설정의 **구글 캘린더 동기화**를 누를 때도 받아옵니다.

```
구글 캘린더 → Apps Script 웹 앱(server/calendar_feed.gs) → JSON → 워치 앱
```

### 1. Apps Script 만들기 (처음 한 번)

1. [script.google.com](https://script.google.com) → **새 프로젝트** → 이름: `Crew Watch Feed`
2. 기본 코드를 지우고 `server/calendar_feed.gs` 내용을 붙여넣고 저장(⌘S)
3. 왼쪽 **톱니바퀴(프로젝트 설정)** → 맨 아래 **스크립트 속성 추가**
   - 속성: `TOKEN` / 값: 남이 모를 긴 문자열 (예: `cw-8f3k2m9q`)
4. 위쪽 함수 선택에서 **testFeed** → **실행** → 권한 검토 → 계정 선택 → 고급 → 이동 → 허용
5. 아래 실행 로그에 스케줄 JSON이 나오면 성공
6. 오른쪽 위 **배포 → 새 배포** → 유형 **웹 앱**
   - 실행 사용자: **나**
   - 액세스 권한: **모든 사용자**
   - **배포** → 웹 앱 URL 복사

### 2. 워치 앱에 주소 넣기

프로젝트 맨 위 `local.properties` 파일 맨 아래에 한 줄 추가합니다. (이 파일은 GitHub에 올라가지 않습니다.)

```
calendar.url=복사한웹앱URL?token=TOKEN값
```

저장 후 **File → Sync Project with Gradle Files** → ▶ 실행.

### 3. 확인

워치 → 알람 설정 → **구글 캘린더 동기화**에 "마지막 HH:mm"이 보이면 연결된 것입니다.

### 캘린더 일정 규칙

| 일정 | 워치 표시 |
|---|---|
| 설명에 `• KE8731Z  GMP 08:25 → RSU 09:25` 같은 구간 줄 | 비행 (일정 시작 = 쇼업) |
| 제목·설명에 STBY / 스탠바이 | 홈 스탠바이 (회사·공항이 있으면 회사 대기) |
| RSV / 리저브 | 리저브 |
| 종일 일정 (ATDO, OFF 등) | OFF |
| 외항 도착 후 다음 비행 사이 날짜 | 레이오버 (자동) |

구간 시각은 각 공항 현지시각으로 읽습니다. 새 외항은 스크립트의 `AIRPORT_TZ`에 추가하세요.

## 전용 워치페이스 (watchface 모듈)

코드 없이 XML만으로 만든 워치페이스(Watch Face Format v2)입니다. 스케줄 정보는 Crew Watch 앱의 컴플리케이션에서 받아오므로 **앱이 먼저 설치되어 있어야** 합니다.

- **스타일:** 3색 밴드 1종 (터치 영역을 띠 모양에 맞추기 위해 1종으로 정리)
- **터치:** ALM 띠 → 알람 설정 / 비행·SHOW·STD → 앱 첫 화면
- **칸 6개:** 비행, 쇼업, 출발 STD, 알람 (기본: Crew Watch) + 왼쪽·오른쪽 (기본: 심박, 걸음 수 / 원하는 정보로 변경 가능)
- **그 외:** 큰 현재 시각, UTC 시각, 날짜, 날씨 온도, 상시표시(AOD) 때는 색 띠를 숨김

### 설치

1. Android Studio 오른쪽 세로 막대의 **Gradle(코끼리 아이콘)** → `CrewWatch → watchface → Tasks → install → installDebug` 더블클릭
2. 워치 화면을 길게 누름 → 오른쪽 끝 **+ 워치페이스 추가** → **Crew Watch Face**
3. 다시 길게 누름 → **꾸미기** → 스타일 선택, 각 칸이 Crew Watch 항목으로 되어 있는지 확인 (비어 있으면 직접 선택)

### 디자인 고치기

`watchface/generate_watchface.py`를 수정하고 실행하면 `res/raw/watchface.xml`이 다시 만들어집니다.

## 상시표시(AOD)

손목을 내려도 앱이 꺼지지 않고 어두운 화면으로 계속 표시됩니다. 워치 설정 → 디스플레이 → **상시표시(Always On Display)**가 켜져 있어야 합니다.

## 스케줄 데이터 형식 (다음 단계 PDF 연동용)

시각은 모두 UTC(`Z`)입니다.

```json
{
  "duties": [
    { "type": "FLIGHT", "date": "2026-12-15", "showup": "2026-12-14T22:40:00Z",
      "legs": [ { "flt": "KE017", "dep": "ICN", "arr": "LAX",
                  "std": "2026-12-15T00:40:00Z", "sta": "2026-12-15T11:10:00Z", "acft": "B777-300ER" } ] },
    { "type": "HOME_SBY", "date": "2026-12-16", "start": "2026-12-15T20:00:00Z", "end": "2026-12-16T08:00:00Z" },
    { "type": "COMPANY_SBY", "date": "2026-12-17", "start": "...", "end": "...", "place": "운항본부" },
    { "type": "RESERVE", "date": "2026-12-18", "start": "...", "end": "..." },
    { "type": "LAYOVER", "date": "2026-12-19", "place": "LAX" },
    { "type": "OFF", "date": "2026-12-20" }
  ]
}
```

## 폴더 구조

```
app/src/main/java/com/flysmart/crewwatch/
├── model/          Duty, Leg (스케줄 모델)
├── data/           스케줄 저장소, 샘플, 설정, 알람 계산, 시각 포맷
├── alarm/          알람 등록·수신·알람 화면·알림
├── ui/             오늘 화면, 설정 화면, 색상
└── complication/   워치페이스 칸 4종
```

## 진행 상황 (2026-12-12 기준)

**완료**
- 워치 앱: 오늘·다음 듀티 화면, 쇼업 전·출발 알람, 설정, 상시표시, 컴플리케이션 4종
- 스케줄: 구글 캘린더 #iflight 일정 12/12~12/19를 앱에 내장 (assets/schedule.json)
- 전용 워치페이스: 워치 9(SM-L350)에 적용 완료, 3색 밴드 스타일 확인

**다음 할 일**
1. 12/13 04:25(또는 설정값) 쇼업 알람이 실제로 울렸는지 확인
2. 구글 캘린더 연동: Apps Script 배포 + local.properties에 calendar.url 추가 (위 "구글 캘린더 연동" 참고)
3. ALM 띠 터치 → 알람 설정 열리는지 확인
4. Android Gradle Plugin·Kotlin 업그레이드 (앱이 안정된 뒤)

## 다시 시작할 때 (맥)

1. Android Studio 열기 → **⌘T** (최신 코드 받기)
2. 워치: 개발자 옵션 → 무선 디버깅 켜기 → 화면의 IP:포트 확인
3. 터미널: `adb connect IP:포트` (페어링은 다시 할 필요 없음)
4. 빌드: Android Studio에서 `gradle :app:assembleDebug :watchface:assembleDebug` 실행
5. 설치:
   ```
   adb -s IP:포트 install -r ~/StudioProjects/w/app/build/outputs/apk/debug/app-debug.apk
   adb -s IP:포트 install -r ~/StudioProjects/w/watchface/build/outputs/apk/debug/watchface-debug.apk
   ```
