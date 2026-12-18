# 배포 안내

애드체크를 인터넷에 올리는 순서다. 어느 업체에 올릴지는 아직 정하지 않았다. 그래서 **컨테이너 두 개와 환경 변수만으로** 올릴 수 있게 만들어 두었다. 컨테이너를 돌릴 수 있는 곳이면 어디든 같은 순서로 올린다.

업체 요금, 서버 사양 같은 것은 여기 적지 않는다. 올릴 곳을 정한 뒤 그 업체 문서로 확인한다.

## 1. 필요한 것

| 무엇 | 하는 일 | 만드는 법 |
| --- | --- | --- |
| 서버 컨테이너 | API, 작업 대기열(글·광고 만들기), 카드 이미지 그리기(크로미움 포함) | [`backend/Dockerfile`](../backend/Dockerfile). 포트 8080 |
| 화면 컨테이너 | Next.js 화면 | [`web/Dockerfile`](../web/Dockerfile). 포트 3000 |
| PostgreSQL | 모든 데이터 | Supabase의 DB를 써도 되고 따로 둬도 된다. 테스트는 PostgreSQL 18로 돈다 |
| Supabase 로그인 | 이메일·비밀번호 로그인. 서버는 Supabase가 준 로그인 토큰을 검사만 한다 | Supabase 프로젝트의 Authentication. 화면은 로그인에만 Supabase를 쓰고 DB·저장소에는 직접 붙지 않는다 (3장 "Data API 닫기") |
| Supabase 저장소 | 사진·자료 파일 (비공개 버킷) | Supabase 프로젝트의 Storage에 비공개 버킷 하나 (기본 이름 `adcheck`). 서버는 버킷을 만들지 않는다 |
| 주소 두 개 (https) | 화면 주소, 서버 주소 | 도메인과 https 인증서. 대부분의 컨테이너 업체가 https 주소를 준다 |

서버 컨테이너 안에는 파일을 오래 두지 않는다. 컨테이너를 새로 띄우면 안의 파일이 사라지기 때문이다. 그래서 운영에서는 저장소를 꼭 Supabase로 둔다 (`STORAGE_TYPE=supabase`).

## 2. 환경 변수

값 예시는 모두 가짜다. 진짜 값은 업체의 "비밀 값(secret)" 칸에 넣고, 저장소에는 절대 올리지 않는다.

### 서버 (실행할 때 넣는다)

`ADCHECK_ENV=production`으로 띄우면 서버가 시작할 때 아래 "꼭"인 값을 검사한다. 빠졌거나 개발용 값이면 **어떤 환경 변수가 문제인지 이름만** 한꺼번에 알려 주고 시작하지 않는다 (값은 출력하지 않는다). 코드: `ProductionSettings`.

| 이름 | 무엇 | 어디서 얻나 | 꼭 |
| --- | --- | --- | --- |
| `ADCHECK_ENV` | `production`이면 운영 설정 검사를 켠다. 비우면 개발 | 직접 적는다 | 꼭 |
| `DATABASE_URL` | DB 주소. `jdbc:postgresql:`로 시작 | Supabase > Connect > Session pooler. 예: `jdbc:postgresql://db.example.com:5432/postgres?sslmode=require` | 꼭 |
| `DATABASE_USER` · `DATABASE_PASSWORD` | DB 사용자·비밀번호 | 위와 같은 곳 | 꼭 |
| `SUPABASE_URL` | Supabase 프로젝트 주소. 로그인 토큰 검사와 저장소에 쓴다. https | Supabase > Project Settings > API. 예: `https://abcdefgh.supabase.co` | 꼭 |
| `SUPABASE_JWT_SECRET` | 예전 Supabase 프로젝트(HS256 토큰)일 때만. 새 프로젝트는 비운다 | Supabase > Project Settings > JWT | 선택 |
| `STORAGE_TYPE` | `supabase` (운영에서 `local`이면 시작하지 않는다) | 직접 적는다 | 꼭 |
| `SUPABASE_SERVICE_ROLE_KEY` | 저장소에 파일을 올리고 읽는 서버 전용 키. 화면에 절대 넣지 않는다 | Supabase > Project Settings > API keys > service_role | 꼭 |
| `STORAGE_BUCKET` | 버킷 이름. 비우거나 빈 값이면 `adcheck` | Supabase Storage에서 만든 이름 | 선택 |
| `ADCHECK_ENC_KEY_V1` | 저장한 연결 토큰을 암호화하는 키. base64 32바이트. **한 번 정하면 바꾸지 않는다** (바꾸면 저장된 토큰을 못 읽는다) | `openssl rand -base64 32` | 꼭 |
| `ADCHECK_URL_SIGNING_KEY` | 이미지 주소에 서명하는 키. 32글자 이상 | `openssl rand -base64 32` | 꼭 |
| `WEB_ORIGIN` | 화면 주소. 이 주소에서 오는 요청만 받는다(CORS). https, localhost 안 됨 | 화면을 올린 주소. 예: `https://app.example.com` | 꼭 |
| `PUBLIC_BASE_URL` | 서버 자신의 공개 주소. 이미지 주소를 만들 때 쓴다. https, localhost 안 됨 | 서버를 올린 주소. 예: `https://api.example.com` | 꼭 |
| `LLM_PROVIDER` | AI를 어디로 부를지: `routed`(단계마다 Claude·OpenAI·자체 GPU), `auto`·`fal`·`openrouter`·`gemini` | [docs/ai-routing.md](ai-routing.md) | 꼭 (아래 키 중 하나와 함께) |
| `ANTHROPIC_API_KEY` | Claude 키 (`routed`일 때) | console.anthropic.com 또는 GVC가 준 키 | 쓸 AI 키가 하나는 있어야 한다 |
| `ANTHROPIC_BASE_URL` · `ANTHROPIC_MODEL` | 중계 주소(비우면 기본), 모델(비우거나 빈 값이면 `claude-opus-5-5`) | GVC가 주면 넣는다 | 선택 |
| `OPENAI_API_KEY` · `OPENAI_MODEL` · `OPENAI_BASE_URL` | OpenAI (`routed`일 때). 키와 모델이 둘 다 있어야 부른다. 주소는 비우면 기본 주소 | 선정 뒤 | 선택 |
| `GPU_LLM_BASE_URL` · `GPU_LLM_MODEL` · `GPU_LLM_API_KEY` | 자체 GPU 서버 (`routed`일 때). 주소와 모델이 둘 다 있어야 부른다 | 선정 뒤 | 선택 |
| `FAL_KEY` · `OPENROUTER_API_KEY` · `GEMINI_API_KEY` | `auto`·`fal`·`openrouter`·`gemini`일 때의 키 | 각 업체 대시보드 | 선택 |
| `LLM_BUDGET_ANTHROPIC` · `LLM_BUDGET_OPENAI` | 제공자별 월 지출 한도(USD). 비우면 한도 없음 | 직접 정한다 | 권장 |
| `ADCHECK_CREDITS_FREE` · `ADCHECK_CREDITS_PAID` | 요금제별 한 달 제작 수 (기본 5 · 100) | [docs/credits.md](credits.md) | 선택 |
| `INSTAGRAM_APP_ID` · `INSTAGRAM_APP_SECRET` · `INSTAGRAM_REDIRECT_URI` | 인스타 연결. 앱 ID를 넣으면 시크릿과 https 돌아올 주소도 꼭 있어야 한다 | 메타 개발자 앱 | 선택 |
| `FIREBASE_SERVICE_ACCOUNT` | 폰 알림. 비우면 보내지 않는다 | Firebase 서비스 계정 키 | 선택 |

운영에서 시작을 막는 것 (검사 목록):

- 위 표의 "꼭" 값이 비어 있음
- 값 앞뒤에 공백이 있음 (서버 설정은 공백째 받기 때문에, 예를 들어 `STORAGE_TYPE="supabase "`는 Supabase가 아니다)
- 값 안에 풀 수 없는 `${...}`가 있음 (비밀번호에 `${`가 들어가면 서버 설정이 그 부분을 다른 설정 이름으로 읽는다. 다른 글자로 바꾼다)
- 주소(`WEB_ORIGIN`, `PUBLIC_BASE_URL`, `SUPABASE_URL`, 넣었다면 `INSTAGRAM_REDIRECT_URI`, `ADCHECK_BROWSER_BASE_URL`, `ADCHECK_CORS_EXTRA_ORIGINS`)가 https가 아니거나 localhost·내부 주소 (`localhost.`·`*.localhost`, 10·127·169.254·172.16~31·192.168·100.64~127로 시작하는 IPv4, `0.0.0.0`, IPv6 `::1`·`fc00::/7`·`fe80::/10`, 숫자 하나로 적은 주소)
- `WEB_ORIGIN`·`ADCHECK_CORS_EXTRA_ORIGINS`에 경로·`?`·`#`·사용자 정보가 붙음 (브라우저가 보내는 Origin `https://도메인[:포트]`과 같아야 CORS가 통과한다). `WEB_ORIGIN`은 끝의 `/`도 안 된다 (서버가 뒤에 경로를 붙인다). 추가 CORS 주소의 끝 `/` 하나는 Spring이 떼고 비교하므로 된다
- `PUBLIC_BASE_URL`·`ADCHECK_BROWSER_BASE_URL`·`SUPABASE_URL`에 `?`·`#`·사용자 정보가 붙거나 끝이 `/` (뒤에 `/api/...`를 붙여 `//`가 된다). 경로는 된다
- AI 제공자 주소(`ANTHROPIC_BASE_URL`·`OPENAI_BASE_URL`·`GPU_LLM_BASE_URL`)가 `http://`·`https://`로 시작하고 호스트가 있는 주소가 아님 (예: `/v1`). 자체 GPU는 내부망 http 주소도 된다
- `STORAGE_TYPE`이 `supabase`가 아님
- 키가 개발·테스트용 값과 같음, 암호화 키가 32바이트가 아님, 서명 키가 32글자보다 짧음
- 개발 확인용 AI 경로를 켬 (`ADCHECK_LLM_CLI_MODEL` 구독 명령줄, `ADCHECK_LLM_MAILBOX_DIR` 우체통). 가짜 AI는 운영 이미지에 들어 있지 않다
- 쓸 수 있는 AI 키가 하나도 없음, `LLM_PROVIDER` 값이 잘못됨
- `LLM_PROVIDER=routed`인데 어떤 단계에 부를 제공자가 없음. 이것은 DB의 경로표(`model_config` 등급 GVC)를 읽어야 해서 서버가 DB에 붙은 뒤, 요청을 받기 전에 본다. 지금 배정(V31)으로는 글쓰기(PLAN·COPY)에 Claude나 OpenAI, 사진 단계(PHOTO·PHOTO_KIND·사진이 있는 FACTS)에 사진을 받는 제공자(Claude, 또는 OpenAI), 검수(REVIEW)에 OpenAI나 자체 GPU, 뽑기(SPECS·REVIEWS·BRIEF)에 자체 GPU나 OpenAI가 있어야 한다. **Claude 키 하나만으로는 REVIEW·SPECS·REVIEWS·BRIEF가 막힌다.** 이때는 `ADCHECK_LLM_ROUTE_<단계>=anthropic`으로 그 단계를 Claude로 돌린다 ([docs/ai-routing.md](ai-routing.md)). 카드 디자인(DESIGN)은 실패하면 기본 틀로 그리므로 경고만 남긴다. MATERIALS는 비용 기록에만 쓰는 이름(호출은 FACTS 경로)이라 보지 않는다
- 개발·테스트 프로필(`SPRING_PROFILES_ACTIVE=dev` 또는 `test`)
- `ADCHECK_ENV`에 `production`·`development`가 아닌 값 (예: `prod`라고 잘못 적어 조용히 개발로 도는 일을 막는다)

### 화면 (이미지를 빌드할 때 넣는다)

`NEXT_PUBLIC_`로 시작하는 값은 **빌드할 때 화면 코드에 박힌다.** 실행할 때 바꿔도 소용없고, 바꾸려면 이미지를 다시 만든다. 그래서 `docker build --build-arg`로 넣는다.

| 이름 | 무엇 | 어디서 얻나 | 꼭 |
| --- | --- | --- | --- |
| `NEXT_PUBLIC_API_URL` | 서버 주소. https, localhost 안 됨 | 서버의 `PUBLIC_BASE_URL`과 같은 주소 | 꼭 |
| `NEXT_PUBLIC_SUPABASE_URL` | Supabase 프로젝트 주소 | 서버의 `SUPABASE_URL`과 같은 값 | 꼭 |
| `NEXT_PUBLIC_SUPABASE_ANON_KEY` | 화면용 공개 키 (anon) | Supabase > Project Settings > API keys > anon | 꼭 |
| `ADCHECK_BUILD_CHECK_ONLY` | `1`이면 위 검사를 넘긴다. CI처럼 빌드가 되는지만 볼 때(`npm run build`, `npx next typegen`). **이 결과물은 배포하지 않는다.** `web/Dockerfile`은 이 값을 일부러 받지 않는다 | — | 확인용만 |

위 세 값이 비었거나 localhost·내부 주소(서버와 같은 규칙)이거나, 두 주소에 `?`·`#`·사용자 정보가 붙거나 끝이 `/`면 `npm run build`가 이유(변수 이름)를 말하고 실패한다. `npx next typegen`도 설정을 운영 빌드로 읽기 때문에 같은 검사에 걸린다. 예전처럼 가짜 로그인으로 조용히 넘어가지 않는다. 코드: [`web/build-env.ts`](../web/build-env.ts).

화면 컨테이너는 실행할 때 `PORT`(기본 3000)만 바꿀 수 있다.

## 3. 올리는 순서

처음 올릴 때:

1. **Supabase 준비.** 프로젝트를 만들고, Authentication에서 이메일 로그인을 켜고 Site URL을 화면 주소로 적는다. Storage에서 비공개 버킷(`adcheck`)을 만든다. DB를 Supabase로 쓰면 Connect 화면에서 접속 정보를 받는다.
2. **키 만들기.** `openssl rand -base64 32`를 두 번 돌려 `ADCHECK_ENC_KEY_V1`과 `ADCHECK_URL_SIGNING_KEY`를 만든다. 암호화 키는 잃어버리면 저장된 연결을 못 읽으니 안전한 곳에 따로 적어 둔다.
3. **서버 이미지 만들기.** `docker build -t adcheck-backend backend`
4. **서버 올리기.** 2장의 서버 환경 변수(`ADCHECK_ENV=production` 포함)를 넣고 띄운다. 서버는 시작할 때 DB 표를 스스로 만든다/고친다(Flyway 마이그레이션). 설정이 빠졌으면 로그에 이름이 나오고 멈추니, 고치고 다시 띄운다.
5. **서버 확인.** `https://<서버 주소>/api/public/health`가 `{"status":"ok"}`(200)를 돌려주면 된다.
   이어서 아래 "Data API 닫기"를 한다.
6. **화면 이미지 만들기.** 서버 주소가 정해진 뒤에 만든다.
   ```bash
   docker build -t adcheck-web \
     --build-arg NEXT_PUBLIC_API_URL=https://api.example.com \
     --build-arg NEXT_PUBLIC_SUPABASE_URL=https://abcdefgh.supabase.co \
     --build-arg NEXT_PUBLIC_SUPABASE_ANON_KEY=가짜-anon-키 web
   ```
7. **화면 올리기.** 띄우고, 그 주소가 서버의 `WEB_ORIGIN`과 같은지 본다. 다르면 서버의 `WEB_ORIGIN`을 고쳐 다시 띄운다.

업체에 적어 둘 것:

- 서버의 상태 확인 주소: `GET /api/public/health` (로그인 없이 열린다. DB에 닿으면 200, 아니면 503. 안쪽 정보는 내보내지 않는다. 연결 풀이 다 차도 3초 안에 503으로 답하고, 확인 요청이 겹치면 DB에는 한 번만 묻는다)
- 화면의 상태 확인 주소: `/login` (200이면 된다)
- **멈출 때 기다리는 시간을 40초 이상**으로. 서버는 멈추라는 신호(SIGTERM)를 받으면 새 요청과 새 대기열 작업·사진 분석을 더 받지 않고, 하던 요청과 작업을 단계마다 최대 30초까지 마친다. 업체가 그보다 먼저 강제로 끄면(도커 기본은 10초) 하던 일이 끊긴다.

### Data API 닫기 (꼭)

Supabase는 DB의 `public` 표를 인터넷 API(Data API, `rest/v1`)로 열어 둘 수 있다. 화면용 키(anon)는 공개 값이라, 이 API가 열려 있고 권한이 남아 있으면 로그인한 사용자가 서버를 거치지 않고 표를 읽고 쓸 수 있다 (예: 작업을 직접 넣어 크레딧을 우회, 검수 결과 바꾸기, 비용 기록 지우기, 사진 경로를 남의 파일로 바꾸기). 애드체크 화면은 DB에 직접 붙지 않으므로 이 길은 필요 없다.

1. 마이그레이션 `V36__close_direct_access.sql`이 서버 첫 시작 때 자동으로 적용된다. **우리 앱의 표(V1~V35가 만든 28개, 파일에 이름을 적어 둠)만** 다룬다: 그 표의 anon·authenticated 정책을 지우고, RLS를 켜고(정책이 없으니 소유자 밖은 전부 거절), 그 표와 그 표가 가진 시퀀스의 두 역할 권한을 거둔다. 그리고 마이그레이션을 실행한 역할이 이 스키마에 앞으로 만들 표·시퀀스도 두 역할에 열리지 않게 한다. 같은 `public`에 있는 다른 표·정책·권한과 함수 권한은 건드리지 않는다.
2. Supabase 대시보드에서 Data API를 끄거나, 노출할 스키마(Exposed schemas)에서 `public`을 뺀다. (메뉴 이름은 Supabase 화면에서 확인한다)
3. `flyway_schema_history`는 마이그레이션 안에서 바꾸지 않았다 (Flyway가 적용 중에 쓰는 표라서). 서버가 처음 뜬 뒤 SQL 편집기에서 한 번 돌린다:
   ```sql
   alter table public.flyway_schema_history enable row level security;
   revoke all on public.flyway_schema_history from anon, authenticated;
   ```
4. 확인 (SQL 편집기). 세 줄 모두 결과가 0줄이어야 한다. 서버가 붙는 역할이 가진 표만 본다 (`postgres`가 아니면 바꾼다). 다른 역할의 표가 나오면 그 표는 우리 것이 아니니 따로 판단한다:
   ```sql
   -- anon·authenticated에 열린 정책
   select p.tablename, p.policyname from pg_policies p join pg_tables t on t.schemaname = p.schemaname and t.tablename = p.tablename
   where p.schemaname = 'public' and t.tableowner = 'postgres' and p.roles && array['anon', 'authenticated', 'public']::name[];
   -- 두 역할에 남은 표·시퀀스 권한
   select g.grantee, g.table_name, g.privilege_type from information_schema.role_table_grants g
   join pg_class c on c.relname = g.table_name join pg_namespace n on n.oid = c.relnamespace and n.nspname = g.table_schema
   where g.table_schema = 'public' and g.grantee in ('anon', 'authenticated') and c.relowner = 'postgres'::regrole;
   -- RLS가 꺼진 표
   select relname from pg_class c join pg_namespace n on n.oid = c.relnamespace
   where n.nspname = 'public' and c.relkind in ('r', 'p') and not c.relrowsecurity and c.relowner = 'postgres'::regrole;
   ```
   로그인한 사용자 흉내로도 확인할 수 있다: `begin; set local role authenticated; select * from public.jobs limit 1; rollback;` → `permission denied`가 나와야 한다.
5. 앞으로 표를 더하는 마이그레이션에서 anon·authenticated 정책이나 권한을 다시 만들지 않는다 (테스트 `SupabaseDirectAccessTest`가 막는다). 새 표는 기본 권한 덕에 두 역할에 열리지 않지만 RLS는 저절로 켜지지 않으니, 그 마이그레이션에서 `enable row level security`를 함께 쓴다.

## 4. 올린 뒤 확인할 것

1. 서버 `/api/public/health`가 200
2. 화면을 열고 회원가입·로그인이 된다 (가짜 로그인 화면이 나오면 화면 이미지를 잘못 만든 것이다)
3. 브랜드와 제품을 만들고 사진을 올린다 → 사진이 보인다 (Supabase 저장소가 맞다)
4. 결과물을 하나 만든다 → 끝까지 만들어진다 (AI 키가 맞다). 이때 실제 AI 비용이 든다
5. 서버 로그에 `AI 경로 ... 건너뜀`이나 오류가 없는지 본다
6. 서버를 한 번 다시 띄워도 사진·결과물이 그대로 있다
7. "Data API 닫기"의 확인 SQL 세 줄이 모두 0줄이다

## 5. 되돌리기

- 새 버전에 문제가 있으면 **이전 이미지로 다시 띄운다.** 그래서 이미지는 버전(예: 커밋 번호)을 붙여 남겨 둔다.
- **DB 마이그레이션은 되돌릴 수 없다.** 새 버전이 시작할 때 DB 표를 바꿨으면(새 `V*.sql`), 이전 이미지는 바뀐 표와 맞지 않을 수 있다. Flyway는 자동으로 되돌리지 않는다. 그러니:
  - 새 `V*.sql`이 들어간 버전을 올리기 **전에** DB를 백업한다 (6장).
  - 표를 지우거나 이름을 바꾸는 마이그레이션은 피하고, 더하는 쪽으로만 만든다. 그래야 이전 버전도 대개 그대로 돈다.
  - 그래도 이전 버전이 돌지 않으면 백업으로 DB를 되살린 뒤 이전 이미지를 띄운다. 백업 뒤에 생긴 데이터는 잃는다. 되살릴 때는 6장 "되살리기"의 순서를 따른다 (이미 올라간 인스타 게시가 또 올라가지 않게).
- 이미 적용된 `V*.sql` 파일은 고치지 않는다 (서버가 체크섬이 다르다며 시작하지 않는다). 고칠 것은 새 파일로 더한다.

## 6. DB 백업

- Supabase를 쓰면 프로젝트 설정의 백업 기능을 먼저 확인한다 (요금제마다 다르니 그쪽 문서로 확인한다).
- 따로 받아 두려면: `pg_dump --format=custom --file=adcheck-YYYYMMDD.dump "<DB 주소>"` (주소는 `postgresql://` 형식. `jdbc:`는 뺀다). 되살리기는 `pg_restore`.
- 새 마이그레이션이 들어간 버전을 올리기 전에는 꼭 한 번 받는다.

### 되살리기

백업에는 그때 기다리던 작업(`jobs`의 `QUEUED`·`RUNNING`)이 그대로 들어 있다. 서버를 켜면 이 작업이 다시 돈다.

- **인스타 게시(PUBLISH)**: 백업 뒤에 이미 올라갔다면 또 올라간다.
- **광고 만들기(GENERATE)**: 다시 돌면서, 자동 게시(`ig_accounts.auto_publish`)를 켠 계정이면 만든 광고를 새 게시로 등록한다. 백업 뒤에 이미 자동으로 올라간 광고라면 또 올라간다.
- 블로그 글·상세페이지(PAGE)와 자료 읽기(DOCUMENT)는 인스타에 올리지 않으니 그대로 돌아도 된다.

그래서 서버를 켜기 전에 게시·광고 만들기 작업과 자동 게시를 함께 멈춰 두고, 하나씩 확인한 뒤 원래 값으로 되돌린다. 원래 실행 시각(`run_after`, 예: 인스타 한도로 한 시간 미룬 게시)은 보관 표에 적어 두었다가 그대로 되돌린다. 아래 SQL은 `RestoreRunbookTest`가 이 문서에서 그대로 꺼내 내장 PostgreSQL(V1~V36)에서 돌려 본다. 고치면 테스트도 함께 돈다.

1. 서버를 끈 채로 DB를 되살린다 (`pg_restore`).
2. 서버를 켜기 **전에** SQL 편집기에서 멈춰 둔다 (보관 표 두 개를 만든다):
   ```sql
   -- 되살리기 2: 멈추기
   create table restore_hold_jobs as
       select id, kind, status, run_after, attempts from jobs
       where kind in ('PUBLISH', 'GENERATE') and status in ('QUEUED', 'RUNNING');
   create table restore_hold_auto as select id from ig_accounts where auto_publish;
   create table restore_already_posted (post_id uuid primary key);
   update ig_accounts set auto_publish = false where id in (select id from restore_hold_auto);
   update jobs set status = 'QUEUED', locked_at = null, run_after = now() + interval '100 years', updated_at = now()
   where id in (select id from restore_hold_jobs);
   ```
3. 멈춘 작업을 본다:
   ```sql
   -- 되살리기 3: 보기
   select h.id as job_id, h.kind, h.status as was_status, h.run_after as was_run_after,
          j.payload->>'postId' as post_id, p.content_id, p.ig_account_id, r.brand_id, j.created_at
   from restore_hold_jobs h join jobs j on j.id = h.id
   left join posts p on p.id = (j.payload->>'postId')::uuid
   left join requests r on r.id = j.request_id
   order by j.created_at;
   ```
4. 이제 서버를 켜도 된다. 블로그 글·상세페이지·자료 읽기는 돌고, 게시와 광고 만들기는 멈춰 있고, 자동 게시는 꺼져 있다.
5. 3번 목록의 게시(PUBLISH)마다 그 인스타 계정에 이미 올라갔는지 눈으로 확인한다. **이미 올라간 것만** 그 `post_id`를 적는다 (여러 개면 줄마다 하나):
   ```sql
   insert into restore_already_posted values ('<post_id>');
   ```
   다 적었으면 그 게시를 끝난 것으로 바꾼다 (다시 올리지 않는다):
   ```sql
   -- 되살리기 5: 이미 올라간 게시 닫기
   update posts set status = 'PUBLISHED', published_at = coalesce(published_at, now()), error = null
   where id in (select post_id from restore_already_posted);
   update jobs set status = 'DONE', locked_at = null, error = null, updated_at = now()
   where id in (select id from restore_hold_jobs) and kind = 'PUBLISH'
     and (payload->>'postId')::uuid in (select post_id from restore_already_posted);
   ```
6. 나머지 작업을 원래 실행 시각으로 되돌려 다시 연다. 실행 중이던(`RUNNING`) 작업은 끊긴 시도를 세지 않는다. 자동 게시는 아직 꺼져 있으니, 다시 도는 광고 만들기는 광고를 만들기만 하고 올리지 않는다:
   ```sql
   -- 되살리기 6: 다시 열기
   update jobs j set run_after = h.run_after, updated_at = now(),
       attempts = case when h.status = 'RUNNING' then greatest(h.attempts - 1, 0) else h.attempts end
   from restore_hold_jobs h
   where j.id = h.id and j.status = 'QUEUED';
   ```
7. 다시 연 광고 만들기가 끝날 때까지 기다린다. 아래가 0이 되면 된다:
   ```sql
   -- 되살리기 7: 기다리기
   select count(*) from jobs
   where id in (select id from restore_hold_jobs) and kind = 'GENERATE' and status in ('QUEUED', 'RUNNING');
   ```
   이때 만든 광고는 자동으로 올라가지 않는다. 백업 뒤에 이미 올라간 광고가 아니면 사용자가 화면에서 올린다.
8. 자동 게시를 원래대로 켜고 보관 표를 지운다. 마지막 줄이 0이면 끝이다:
   ```sql
   -- 되살리기 8: 마치기
   update ig_accounts set auto_publish = true where id in (select id from restore_hold_auto);
   drop table restore_hold_jobs, restore_hold_auto, restore_already_posted;
   select count(*) from jobs where status in ('QUEUED', 'RUNNING') and run_after > now() + interval '1 year';
   ```
- 사진·자료 파일은 DB가 아니라 Supabase 저장소에 있다. DB만 되살리면 파일과 어긋날 수 있다.
- 암호화 키(`ADCHECK_ENC_KEY_V1`)는 DB 백업과 따로 안전하게 보관한다. 키가 없으면 백업의 연결 토큰을 읽을 수 없다.

## 7. 서버를 여러 대로 늘릴 때

처음에는 **서버 한 대**를 기준으로 만들었다. 2026-12-18에 아래 1)·2)와 크레딧 빈틈을 고쳤다(V37). Codex 검토로 찾은 빈틈도 같은 날 고쳤다. 이제 여러 대로 늘려도 작업·사진 분석·크레딧이 겹치지 않는다. 3)·4)는 남은 것이다.

**1) 멈춘 작업 회수 — 고침 (`JobQueue`, `JobWorker`, `JobLeases`, `jobs.claim_token`)**

- 작업을 가져갈 때마다 새 **표**(`jobs.claim_token`)를 받는다. 회수할 때도 새 표를 받는다. `done`·`fail`·`retryLater`·`defer`·`release`·`progress`·생존 신호는 **표가 같고 `RUNNING`일 때만** 바꾼다. 같은 서버가 자기 작업을 회수한 경우도 표가 달라 막힌다. `jobs.owner`(서버 번호)는 기록용이다.
- 처리하는 동안 그 작업의 표를 범위(`JobLease.CURRENT`)에 잡아 둔다. 결과를 저장하는 곳은 **같은 트랜잭션에서 작업 줄을 잠그고 표를 다시 본다**: 글 저장(`PageRepository.save`, 한 문장), `UnitOfWork`(광고 결과·자동 게시 등록, 자료에서 뽑은 사실과 자료 상태 `ReadDocument`). 표가 바뀌었으면 `JobLeaseLost`를 던지고, 일꾼은 완료·실패·환급·뒤처리를 아무것도 하지 않는다. 그래서 회수당한 서버가 늦게 깨어나도 결과를 저장하거나 자동 게시를 하지 못한다.
- 생존 신호(1분마다)는 **지금 돌리는 작업만** 갱신한다. 신호가 5분 끊기면 다른 서버가 회수한다.
- 한 번의 poll은 작업 20개 또는 1분에서 돌아온다. 같은 스케줄러를 쓰는 회수 주기가 바쁜 대기열 뒤에서 굶지 않는다. 회수한 작업 하나에서 오류가 나도 나머지는 계속한다.
- 실패 뒤처리(`onFailed`)는 `jobs.failure_handled_at` 표시와 한 트랜잭션이다. 뒤처리 전에 서버가 꺼지면 회수 주기가 마저 한다. 크레딧은 작업마다 한 번만 돌려준다.
- 테스트: `JobQueueTest`(`reclaimedJobStillRunningRejectsTheOldClaim`, `heartbeatKeepsOnlyTheRunningJobAlive`), `JobWorkerTest`(`lostLeaseWritesNothing`, `pollReturnsAfterABatchEvenIfJobsKeepComing`, `oneBrokenReclaimDoesNotStopTheRest`), `flow/JobLeaseFlowTest`, `CreditFlowTest.crashBeforeFailureHandlerIsFinishedByRecover`.
- 남은 아주 작은 틈: 마지막 결과 저장이 커밋된 뒤 `done`을 적기 전에 서버 전체가 5분 넘게 멈추면, 회수한 쪽이 다시 처리한다. 결과는 한 번 더 만들어지고 크레딧은 한 번만 다뤄진다. 저장할 때마다 표를 보므로 두 결과가 섞이지는 않는다.
- 시도 횟수를 다 쓴 작업을 회수할 때는 실패·환급 전에 처리기에 결과를 이미 저장했는지 묻는다(`JobHandler.finishedResult`). 광고는 그 작업이 만든 결과물이 있으면 완료로 적고 돌려주지 않는다 (`JobWorkerTest.reclaimedJobThatAlreadySavedItsResultIsDoneWithoutRefund`, `InstagramFlowTest.reclaimedLastAttemptThatSavedItsAdEndsDone`). 이때 완료 알림은 보내지 않고, 저장과 자동 게시 등록 사이에 꺼졌으면 자동 게시도 걸리지 않는다 (사용자가 직접 올린다).
- 자료 읽기(`ReadDocument`)도 사실·자료 상태 저장을 `UnitOfWork`로 묶어 표를 본다. 회수당한 서버는 같은 사실을 한 번 더 넣지 못한다 (`StoreFlowTest.reclaimedDocumentJobCannotSaveFacts`).
- 상세페이지 이미지는 시도마다 새 폴더에 그린다(`StoredPageFiles.write`). 예전 이미지는 글 저장이 성공한 뒤에만 지우고, 회수당해 저장하지 못한 시도는 자기가 그린 것만 지운다(`PageImages.settle`). 늦게 깨어난 서버가 지금 글의 이미지를 지우거나 덮어쓰지 않는다 (`MakePageTest.lostLeaseDeletesOnlyItsOwnImages`).
- 광고 결과물에는 만든 작업 번호를 적는다(`contents.job_id`). 결과물을 저장(·자동 게시)한 뒤 완료를 적기 전에 멈춰 같은 작업이 다시 돌면, 새로 만들지 않고(AI를 다시 부르지 않고) 그 결과물을 쓴다. 자동 게시는 결과물마다 한 번만 건다(`PublishService.autoPublish`): 예전 게시가 실패로 적혔어도(결과를 확인하지 못해 실패로 적혔지만 인스타에는 올라갔을 수 있다) 다시 걸지 않는다. 다시 올릴지는 사용자가 정한다 (`InstagramFlowTest.retriedGenerateJobDoesNotPostTwice`, `retriedGenerateJobDoesNotRepostAfterAnUnknownResult`, `AiUsageRecordingTest.retriedJobReusesItsContent`).
- 업무 모듈의 `TryLater`(예: 사진 분석 기다림)는 5번까지만 미룬다. 넘으면 실패로 끝내 크레딧을 돌려준다(`JobWorker.MAX_TRY_LATER`). 처리기가 정하는 `DeferJob`(인스타 한도 등)은 처리기가 횟수를 정한다 (`JobWorkerTest.tooManyTryLatersFailTheJobAndRefund`).

**2) 사진 분석 중복 — 고침 (`PhotoAnalysis`, `PhotoAnalysisRepository`, `assets.analysis_claim`)**

- 분석하기 전에 조건부 UPDATE 한 문장으로 사진을 가져가고 표(`assets.analysis_claim`)를 받는다. 기한은 2분이고 분석하는 동안 30초마다 늘린다. 분석이 오래 걸려도 살아 있는 서버의 사진은 다른 서버가 가져가지 못한다. 서버가 꺼지면 2분 뒤 다시 가져간다.
- 결과 저장(`complete`)은 표가 같을 때만 한다. 기한이 지나 다른 서버가 가져간 뒤 늦게 끝난 결과는 버린다.
- 기한 늘리기는 사진마다 따로 띄운다. 한 사진의 UPDATE가 잠금에 막혀도 다른 사진의 기한은 계속 늘어난다 (`PhotoAnalysisTest.blockedRenewDoesNotStopOtherPhotosRenewing`).
- 한 사진을 가져갈 수 있는 횟수는 3번이다(`assets.analysis_tries`). 분석 중 서버가 거듭 꺼진 사진은 그 뒤 기본 종류로 끝낸다. 분석 전으로 영영 남지 않는다 (`PhotoClaimTest.photoThatKeepsCrashingEndsWithTheDefaultKind`).
- 기다리는 사이 새로 올린 사진(아직 분석 전)은 그 광고에 넣지 않는다. 다음 광고부터 쓴다 (`AiUsageRecordingTest.photoAddedWhileWaitingIsLeftOut`).
- 광고 제작이 시작될 때 기다리는 사진을 다른 서버가 분석 중이면 기다린다. 그래도 끝나지 않으면 분석 전 사진으로 만들지 않고 작업을 1분 미룬다(`TryLater`). 분석 중 `Error`가 나도 기다리는 쪽에 알린다.
- 테스트: `catalog/application/PhotoClaimTest`(`slowAnalysisKeepsItsClaimWhileRenewing`, `lateResultAfterTheClaimMovedIsDropped`), `PhotoAnalysisTest`(`photoHeldByAnotherServerDefersTheAdJob`, `errorDuringAnalysisStillEndsTheWait`).

**크레딧 빈틈 — 고침**

- 마지막 크레딧: 인스타 광고 요청 문장을 AI로 읽기 전에 크레딧 1개를 DB 한 문장으로 **잡아 둔다**(`credit_spends.held_until`, 30분). 요청이 살아 있는 동안 5분마다 기한을 늘린다(`SubmitAd.keep`). 작업 등록은 **기한 안의 것만** 쓴다. 기한이 지난 것을 돌려줄 때는 돌려주는 문장 안에서 기한을 다시 본다. 그래서 쓰는 중인 크레딧이 돌려받아져 다른 요청이 또 잡는 일이 없다. 놓기에서 오류가 나도 요청 결과를 바꾸지 않는다 (못 놓은 것은 기한 뒤 회수 주기가 돌려준다).
- 테스트: `CreditFlowTest`(`lastCreditLetsOnlyOneAdRequestCallAi`, `expiredHoldIsGivenBackOnce`, `holdKeptAliveIsNotGivenBackByALateExpiry`, `expiredHoldIsNotUsedForAJob`), `ad/application/request/SubmitAdTest`, `JobWorkerTest.expiredHoldsGoBackThroughTheRecheckingExpire`.
- 기한이 지난 자기 몫이 아직 남아 있으면, 작업을 등록할 때 먼저 돌려받고 새로 쓴다. 마지막 크레딧에서 자기가 잡아 둔 것 때문에 거절되지 않는다 (`CreditFlowTest.expiredHoldIsNotUsedForAJob`).
- 만드는 중에 지운 글: 작업을 실패로 끝내 크레딧을 한 번만 돌려준다 (`CreditFlowTest.pageDeletedWhileBeingMadeGivesTheCreditBackOnce`).
- V37은 이미 실패로 끝난 작업을 "뒤처리 했음"으로 채우되, 대상이 아직 끝나지 않은 것은 비워 둔다: 글(마지막 작업이 실패했는데 대기·만드는 중), 자료(마지막 작업이 실패했는데 대기·읽는 중), 게시(그 작업의 게시가 아직 대기). 첫 회수 주기에 실패로 끝난다. 광고 만들기의 뒤처리는 알림뿐이라 채운다 (`flow/StuckPageMigrationTest`).
- 새 표는 RLS를 켜야 한다: `flow/RlsEverywhereTest`가 우리 스키마에 RLS가 꺼진 표가 있으면 실패한다.

**V37을 올리는 순서 (새 버전과 옛 버전을 섞어 돌리지 않는다)**

- 옛 서버는 표를 모르므로, 새 서버와 함께 돌면 서로의 작업·사진을 가져가거나 덮어쓸 수 있다. 그래서 **바꾸면서 하나씩 올리기(rolling)는 하지 않는다.** 옛 서버의 일꾼을 모두 멈춘 뒤(새 작업을 안 가져가게 하고 하던 작업이 끝나기를 기다림) V37을 적용하고 새 서버를 띄운다.
- V37은 `jobs`·`assets`·`credit_spends`·`contents`에 열을 더하고 `jobs`를 한 번 훑어 채운다. 표가 크면 그동안 잠긴다. 사용자가 적은 때에 한다.
- **옛 버전으로 되돌릴 때**: V37의 열은 그대로 두어도 옛 버전이 돈다 (옛 코드는 새 열을 모른다). 단, 옛 버전은 잡아 둔 크레딧(`credit_spends.held_until`)을 돌려주지 않는다. 되돌리기 전에 새 서버를 모두 멈추고, 남은 것을 한 번 돌려준다:
  `with back as (update credit_spends set refunded_at = now() where held_until is not null and refunded_at is null returning user_id, month), counted as (select user_id, month, count(*) as n from back group by user_id, month) update credit_months m set used = greatest(m.used - c.n, 0), updated_at = now() from counted c where m.user_id = c.user_id and m.month = c.month;`
  작업 표·사진 표는 옛 버전이 무시하므로 정리하지 않아도 된다. 다시 새 버전으로 올릴 때도 위 순서(옛 일꾼을 모두 멈춘 뒤)를 지킨다.
  `jobs.failure_handled_at`은 V37부터 넣을 때 채워지고 이 버전이 실패를 적을 때만 비운다. 그래서 옛 버전이 넣거나 실패로 적은 작업은 다시 올린 뒤 회수 주기가 또 뒤처리하지 않는다 (그 사이 다시 만들어 끝난 글이 실패로 바뀌지 않는다, `StuckPageMigrationTest.failureWrittenByTheOldVersionIsNotHandledAgain`). 단, 되돌리기 직전에 이 버전이 실패를 적고 뒤처리 전에 꺼진 작업은 다시 올린 뒤 뒤처리된다.

**알려진 남은 문제 (Codex 3차 검토의 중간 4건, 아직 안 고침)**

- 내보내기가 글을 읽은 뒤 고치기가 성공해 예전 이미지를 지우고, 내보내기 재검수가 실패하면 지운 이미지 경로와 이전 초안이 다시 저장될 수 있다 (`PageQueries`, `EditPage`).
- 그리는 사이 글을 지우면 고치기 API가 지운 새 이미지 경로를 담은 성공 응답을 돌려준다 (`EditPage`).
- 재료를 읽은 직후 새 사진의 분석이 끝나면 빼는 목록에서 빠져, 분석 전 기본 종류로 광고 카드에 들어갈 수 있다 (`GenerateAd`, `CatalogForAds`).
- 상세페이지 이미지를 여러 장 저장하다 중간에 실패하면 앞에 저장한 파일이 지워지지 않고 남는다. 시도마다 새 폴더라 쌓인다 (`StoredPageFiles`, `MakePage`).

**알려진 남은 문제 (Codex 4차 검토, 아직 안 고침. 배포 뒤 되돌리기를 하기 전에 다시 본다)**

- V37 전부터 대기하던 작업이 옛 버전에서 실패하면 `failure_handled_at`이 비어 있어, 다시 올린 뒤 또 뒤처리될 수 있다 (끝난 글이 실패로 바뀔 수 있음).
- 옛 버전으로 되돌린 동안 넣은 작업이 실패를 적은 직후 뒤처리 전에 꺼지면, 기본값 때문에 다시 올려도 뒤처리되지 않아 글이 "만드는 중"에 남고 다시 만들기도 막힌다 (`JobQueue`, `PageRequests`).
- 자료 읽기의 단계 저장(`READ`·`EXTRACT`)은 작업 표를 보지 않아, 늦게 깨어난 서버가 끝난 자료를 "읽는 중"으로 되돌릴 수 있다. 사실·제품 저장은 막혀 있다 (`ReadDocument`).
- 다른 문서 둘이 가격이 빈 같은 제품 둘을 반대 순서로 고치면 DB 교착이 나 한쪽이 처음(AI 분석)부터 다시 돈다. 데이터는 깨지지 않는다 (`ReadDocument`, `ProductRepository`).

**3) 서버마다 따로 기억하는 것 — 남음**

- AI 모델 설정표(`model_config`)는 서버마다 읽어 기억해 둔다(`ModelConfig`). 표를 바꾸면 모든 서버를 다시 띄워야 한다.
- 한도·장애로 잠시 쉬는 AI 제공자 정보(`LlmRouter`)도 서버마다 따로다. 틀리지는 않지만 서버마다 한 번씩 실패를 겪는다.

**4) 멈출 때 끊긴 작업 — 일부 남음**

- 종료 신호를 받으면 새 작업은 가져가지 않는다 (`JobWorker.stopTakingNewJobs`, `PhotoAnalysisWorker.stopTakingNewPhotos`). 가져오는 사이에 종료가 시작되면 그 작업은 돌리지 않고 대기열로 되돌린다(`JobQueue.release`). 사진은 실행기에 넘기기 직전에 한 번 더 본다. 그래도 "다시 본 뒤 넘기기까지"의 아주 짧은 틈은 남는다. 그때 넘어간 일은 하던 일과 똑같이 처리된다. 하던 작업은 30초까지 기다린다. 더 긴 AI 작업은 끊기고, `RUNNING`으로 남았다가 **5분 뒤** 회수된다 (예전 30분). 그동안 사용자 화면에는 "만드는 중"으로 보인다.

## 8. 사용자가 정할 것

- [ ] 어디에 올릴지 (서버 컨테이너, 화면 컨테이너, PostgreSQL을 각각 어디에)
- [ ] 도메인과 주소 두 개 (화면 주소, 서버 주소)
- [ ] Supabase 프로젝트 (새로 만들지, 지금 것을 쓸지. 리전), Data API를 끌지 `public`만 뺄지
- [ ] DB를 Supabase에 둘지 따로 둘지, 백업 방법과 주기
- [ ] 운영에서 쓸 AI 경로와 키 (`LLM_PROVIDER`, GVC 키 사용 여부)와 월 지출 한도. `routed`라면 단계마다 부를 제공자 (키가 Claude 하나뿐이면 `ADCHECK_LLM_ROUTE_<단계>`로 돌릴 단계)
- [ ] 요금제별 제작 수 (`ADCHECK_CREDITS_FREE`·`ADCHECK_CREDITS_PAID`)
- [ ] 인스타 연결·폰 알림을 처음부터 켤지
- [ ] 이미지 버전 이름 규칙과 보관 기간 (되돌리기용)
