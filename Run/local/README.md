# Run/local — 로컬 실행 코드

**내 컴퓨터에서** 백엔드와 화면을 띄우고, 테스트·타입 생성·문서 만들기를 돌리는 명령을 한 곳에 모았다.
Node만 있으면 Windows·macOS·Linux에서 같은 명령으로 돈다. (화면 폴더는 `web/`)
서버(운영)에서 실행하는 코드는 옆 폴더 `Run/server/`에 둔다. 아직 작업 중이라 비어 있다. 지금 서버 배포는 [deploy/](../../deploy/README.md)의 스크립트로 한다.

## 가장 간단하게

| 하는 일 | 맥 (Finder) | Windows (탐색기) | 터미널 |
| --- | --- | --- | --- |
| 실제 연결로 띄우기 (브라우저까지 자동으로 열림) | `real.command` 두 번 누르기 | `real.cmd` 두 번 누르기 | `npm start` |
| 연습용으로 띄우기 (비용 없음) | `dev-safe.command` 두 번 누르기 | `dev-safe.cmd` 두 번 누르기 | `npm run start:safe` |
| 폰 화면을 맥에 띄우기 (안드로이드, USB) | `phone.command` 두 번 누르기 | — | — |
| 끄기 | 띄운 창에서 Ctrl+C, 또는 `stop.command` | 띄운 창에서 Ctrl+C, 또는 `stop.cmd` | `npm run stop` |

`phone.command`는 USB로 연결한 안드로이드 폰을 맥 서버(8080)에 잇고 폰 화면을 맥 창에 띄운다 (scrcpy, 없으면 처음에 설치). 서버를 먼저 켜 둔다.

맥에서 `.command`를 처음 열 때 "확인되지 않은 개발자" 경고가 나오면 파일을 오른쪽 클릭 → 열기 → 열기를 한 번 누른다.

**`.cmd` 파일은 Windows 탐색기에서 두 번 눌러야 실행된다.** VS Code의 파일 목록에서 두 번 누르면 실행되지 않고 편집 창에 열린다. VS Code 안에서는 파일을 오른쪽 클릭 → "파일 탐색기에 표시" 뒤에 두 번 누르거나, 터미널에서 `npm start`를 쓰거나, 왼쪽 아래 "NPM 스크립트" 목록에서 `start` 옆의 ▶를 누른다.

`npm start`는 **실제 연결**로 뜬다: `backend/.env`·`web/.env.local`의 실제 DB·Supabase 로그인·실제 AI(기본 Gemini)·인스타 공개 주소(ngrok). AI 비용이 들고 실제 DB에 저장된다 (아래 `real`).
연습용(`start:safe`)은 가짜 AI·로컬 저장소·가짜 로그인·내장 DB로 뜬다 (비용 없음, 바깥 서비스에 닿지 않음). 로그인 화면에서 이메일만 넣으면 된다.
처음 한 번은 내려받기 때문에 몇 분 걸린다. 준비되면 창에 "준비됐습니다"가 나오고 브라우저가 열린다.

## 쓰는 법

저장소 맨 위 폴더에서 아래 셋 중 편한 것으로 부른다. 모두 같은 `run.mjs`를 돌린다.

```bash
npm run dev:safe                 # 맨 위 package.json 의 명령
node Run/local/run.mjs dev --safe  # 직접
```

맥은 `Run/local/`의 `.command`, Windows는 `.cmd` 파일을 두 번 눌러도 된다.

| 하고 싶은 일 | npm | 직접 | Windows 두 번 누르기 |
| --- | --- | --- | --- |
| 백엔드와 화면 함께 띄우기 | `npm run dev` | `node Run/local/run.mjs dev` | `dev.cmd` · `dev.command` |
| 실제 연결로 함께 띄우기 (실제 DB·로그인·AI·ngrok) | `npm run real` | `node Run/local/run.mjs real` | `real.cmd` · `real.command` |
| 바깥 서비스에 닿지 않게 함께 띄우기 | `npm run dev:safe` | `node Run/local/run.mjs dev --safe` | `dev-safe.cmd` · `dev-safe.command` |
| 백엔드만 | `npm run backend` | `node Run/local/run.mjs backend` | |
| 화면만 | `npm run frontend` | `node Run/local/run.mjs frontend` | |
| 폰·에뮬레이터에서 앱 (서버 종류에 맞춰 로그인 자동, adb reverse 포함) | `npm run mobile` | `node Run/local/run.mjs mobile` | |
| 켜진 것 끄기 | `npm run stop` | `node Run/local/run.mjs stop` | `stop.cmd` · `stop.command` |
| 백엔드 테스트 | `npm test` | `node Run/local/run.mjs test` | |
| 올리기 전 확인 (테스트 → 린트 → 빌드) | `npm run check` | `node Run/local/run.mjs check` | |
| 백엔드 규격 → 웹·앱 타입 | `npm run gen:api` | `node Run/local/run.mjs gen-api` | |
| API 규격이 그대로인지 확인 (리팩터링 때) | `npm run api-check` | `node Run/local/run.mjs api-check` | |
| 설명 문서·정의서 자동 검사 | `npm run docs` | `node Run/local/run.mjs docs` | |

띄운 뒤: 백엔드 http://localhost:8080 · 화면 http://localhost:3000

`--open`을 붙이면 `dev`·`real`로 띄운 뒤 준비됐을 때 브라우저를 자동으로 연다. `.cmd` 파일과 `npm start`에는 이미 붙어 있다.

`--` 뒤에 적은 것은 그대로 넘어간다.

```bash
node Run/local/run.mjs test -- -Prender                        # 실제 크로미움 렌더링까지
node Run/local/run.mjs test -- --tests '*StorageConfigTest'    # 테스트 하나만
node Run/local/run.mjs docs -- --mark-reviewed                 # 정의서 검토를 마쳤다고 표시
```

## `real`: 실제 연결로

`dev`(`bootTestRun`)는 `.env`가 있어도 DB는 항상 내장 DB, 로그인은 가짜다. 실제로 쓰는 것처럼 확인하려면 `real`로 띄운다.

| 부품 | `real`일 때 |
| --- | --- |
| 백엔드 | `bootRun` (`backend/.env`·`local.properties` 그대로) |
| DB | `.env`의 `DATABASE_URL` (실제 Supabase DB) |
| 로그인 | `web/.env.local`의 Supabase 로그인 |
| AI | `.env`의 키. 공급자를 안 정했으면 Gemini (`LLM_PROVIDER`로 바꾼다) |
| 인스타 공개 주소 | `.env`의 `NGROK_DOMAIN`으로 ngrok을 같이 띄운다. 이미 켜져 있으면 그대로 쓰고, 없거나 꺼져도 나머지는 계속 |

`.env` 값은 화면에 찍지 않는다. 끄면 이 명령이 띄운 ngrok도 같이 꺼진다.

## `--safe`: 바깥 서비스에 닿지 않게

`backend/.env`·`backend/local.properties`·`web/.env.local`에 실제 Supabase·AI 설정이 있어도, `--safe`를 붙이면 아래 구현으로 뜬다 (환경 변수가 설정 파일보다 먼저라서).

| 부품 | `--safe`일 때 |
| --- | --- |
| AI | 가짜 AI (비용 없음). AI 키 환경 변수를 비워서, 개발 서버가 키 없음 → 가짜 AI로 뜬다 |
| 파일 저장소 | 로컬 디스크 (`backend/data/storage`) |
| 인스타 | 따로 막지 않는다. 인스타 연결은 사용자가 직접 로그인해야 하므로 누르지 않으면 닿지 않는다 |
| 화면 로그인 | 개발용 가짜 로그인 (이메일만 넣으면 됨) |
| DB | 내장 PostgreSQL (`bootTestRun`은 원래 내장 DB를 쓴다) |
| 카드 그리기 | 실제 크로미움 그대로 |

`--safe` 없이 띄우면 `.env`에 적힌 그대로 뜬다 (실제 키가 있으면 실제 AI를 부르고 실제 버킷에 저장한다).
가짜 AI로 떴는지는 백엔드 시작 로그의 `가짜 AI(DemoLlmClient)로 동작합니다` 줄로 확인한다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `run.mjs` | 실행 코드 본체. 명령(`backend`·`frontend`·`dev`·`real`·`stop`·`test`·`check`·`gen-api`·`docs`)과 `--safe` |
| `dev.cmd · dev-safe.cmd · real.cmd · stop.cmd` | Windows에서 두 번 눌러 쓰는 묶음. `run.mjs`를 부르기만 한다 |
| `dev.command · dev-safe.command · real.command · stop.command · phone.command` | 맥에서 두 번 눌러 쓰는 묶음. `run.mjs`를 부르기만 한다 |
| `../../package.json` | `npm run …` 으로 부르는 이름표. 의존 패키지는 없다 |

## 규칙·주의

- **`stop`은 8080·3000·54329 포트를 듣는 프로세스를 누가 띄웠든 끈다.** 다른 창에서 띄워 둔 서버도 꺼진다
- 같은 서버가 이미 켜져 있으면 다시 띄우지 않고 알려 준다 (먼저 `stop`)
- `dev`는 둘 중 하나가 꺼지면 나머지도 끈다. Ctrl+C로 끄면 개발용 내장 DB도 같이 끈다
- 새 명령은 `run.mjs`의 `COMMANDS`에 더하고, 이 문서의 표와 맨 위 `package.json`에도 더한다
- 비밀값을 이 폴더의 파일에 적지 않는다. 설정은 `backend/.env` 등에 그대로 둔다
- 화면 패키지(`web/node_modules`)가 없으면 처음 한 번 자동으로 설치한다. JDK 25가 없으면 Gradle이 처음 한 번 내려받는다


## `mobile`: 폰·에뮬레이터에서 앱

서버(8080)를 먼저 켜 두고 실행한다. 개발 로그인 주소(`/api/public/dev/login`)에 GET을 보내 서버 종류를 알아낸다(개발 서버 405, 실제 연결 서버 404). 실제 연결이면 `web/.env.local`의 `NEXT_PUBLIC_SUPABASE_URL`·`NEXT_PUBLIC_SUPABASE_ANON_KEY`를 `flutter run --dart-define`으로 넘기고(화면에는 키를 가림), 개발 서버면 넘기지 않는다(이메일 로그인). 연결된 기기마다 `adb reverse tcp:8080 tcp:8080`. 실제 연결이고 `NGROK_DOMAIN` 공개 주소가 응답하면 `API_URL=https://<공개 주소>`도 넘겨, 설치 뒤에는 USB 없이 붙는다. Flutter·adb는 PATH, 없으면 흔한 설치 자리(`~/development/flutter`, Android SDK `platform-tools`: `ANDROID_HOME`·`~/Library/Android/sdk`·homebrew·`%LOCALAPPDATA%`)에서 찾는다. `--` 뒤는 `flutter run`에 그대로 (예: `npm run mobile -- -d 기기이름`). 팀원 안내는 [docs/guides/team-mobile.md](../../docs/guides/team-mobile.md).
