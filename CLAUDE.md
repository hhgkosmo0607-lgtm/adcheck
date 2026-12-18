# 애드체크 (AdCheck) — 작업 이어받기 안내

이 파일은 이 폴더에서 여는 Claude Code 세션이 처음에 읽는다. 다른 Claude 계정으로 로그인해도 같다.
지난 세션의 대화는 넘어오지 않으므로, 여기와 아래 문서가 이어받을 내용의 전부다.

## 먼저 읽을 것

1. [PLAN.md](PLAN.md) 0장: 지금 상태와 남은 일
2. [README.md](README.md): 무엇을 왜, 흐름, 실측 원가
3. [docs/ai-routing.md](docs/ai-routing.md): 코드와 AI 나누기(0장), 제공자 배정, 실측 원가
4. [docs/store-flow.md](docs/store-flow.md): 자료 → 사실 → 결과물 흐름과 API
5. [docs/page-module.md](docs/page-module.md): 블로그 글·상세페이지 모듈
6. `git log --oneline -20`: 최근 작업

## 배경

- 개인 프로젝트. 온라인 셀러(스마트스토어·자사몰)가 자료를 넣으면 제품별 사실을 정리하고, 확정한 사실만으로 상세페이지·블로그 글·인스타 광고를 만들고 검수한다.
- GVC AI Development Credit Program에 2026-11-29 신청서를 냈다. 신청서 초안은 사용자의 claude.ai 문서(Claude Docs)에 있다.
- 공개 저장소: https://github.com/hhgkosmo0607-lgtm/adcheck (`main`). 공개라서 비밀 값·개인정보를 커밋하지 않는다.
- 원래 프로젝트 Briefly(인스타 캐러셀)를 옮겨 와 만들었다. 문서의 "Briefly"는 그 원본을 가리킨다.

## 사용자와 일하는 방식

- 한국어로, 쉬운 말로 짧게 답한다. 화면에 보이는 말도 쉬운 한국어로 쓴다 ("가게"가 아니라 "브랜드").
- 작업 나누기 (2026-12-18부터): 총괄 세션이 할 일을 정하고 검토·커밋·푸시한다. 코드 작업은 가급적 아래 두 작업자에게 맡긴다. 작은 일은 총괄이 직접 한다.
  - **Claude 작업 세션**: 터미널 탭에서 기본(global) 계정으로 띄운다. `claude --model claude-opus-5-5 "<지시문>"` (`CLAUDE_CONFIG_DIR`를 주지 않는다)
  - **Codex 작업**: `codex exec -m gpt-6.3-astra -s workspace-write --color never -o <보고 파일> - < <지시문 파일>`
  - 한 작업자가 고친 것은 다른 쪽이 검토한다: Claude가 고치면 Codex가 읽기 전용(`-s read-only`)으로, Codex가 고치면 총괄(Claude)이 본다. 같은 파일을 두 작업자에게 동시에 맡기지 않는다.
  - **작업자는 커밋·푸시하지 않는다.** 일이 끝나면 바뀐 것과 테스트 결과를 보고 파일에 쓰고 총괄에 검토를 요청한다. 총괄이 diff와 테스트를 직접 확인한 뒤 커밋·푸시한다.
- 커밋은 사용자가 말할 때만. 푸시는 사용자가 원격에 올리라고 한 뒤로 `origin main`에 해 왔다. 강제 푸시는 하지 않는다.
- 커밋 메시지: `[기능]`·`[수정]`·`[변경]`·`[문서]` 중 하나로 시작하는 한국어 제목, 빈 줄, 짧은 설명. 끝에 `Co-Authored-By:` 줄을 붙인다.
- 비밀 값(`.env`, 키)은 읽거나 출력하거나 복사하지 않는다. 사용자 이메일 같은 개인정보를 바깥 서비스나 커밋에 넣지 않는다.
- 후원사 자료(`A-10-INTUITION(2)/data/tlink`, `var/`)는 가져오지 않는다.
- OpenAI·GPU 모델 이름이나 단가를 지어내지 않는다. Claude 단가는 공식 문서로 확인한 것만 쓴다 (Opus 5.5 입력 $4·출력 $20, Sonnet 5.5 $2·$10, 100만 토큰당).
- 실제 AI를 부르는 실행(유료·구독 사용량)은 사용자가 허락한 범위에서만 한다.

## 코드 구조와 규칙

- `backend/`: Java 25, Spring Boot, PostgreSQL. 패키지 `app.adcheck`, 모듈 `catalog`(자료·사실)·`page`(블로그·상세)·`ad`(인스타)·`platform/ai`(AI 경로). 모듈마다 domain·application·adapter.
- `web/`: Next.js 16, TypeScript. 계층 domain·application·infrastructure·ui. **이 Next.js는 버전이 새로워 `web/AGENTS.md`를 먼저 본다.**
- 지시문(프롬프트): `backend/src/main/resources/prompts/`.
- 아키텍처 테스트가 막는 것 (지키면 통과):
  - 새 클래스가 enum 상수(`Stage.FACTS`, `BlockType.TEXT` 등)를 직접 고르기 (`EnumSpreadTest`). 기존 클래스에 붙이거나 팩토리(`Block.text(...)`)를 쓴다.
  - 메인 코드에서 `java.util.List` 같은 전체 이름 쓰기 (import를 쓴다).
  - 웹 ui 계층에서 kind·status 값 비교 (domain 함수로 뺀다).
- DB 마이그레이션(`db/migration/V*.sql`)은 이미 적용된 파일을 고치지 않는다 (체크섬). 새 파일을 더한다.
- API를 바꾸면 웹 타입을 다시 만든다: `cd backend && ./gradlew exportOpenApi`, `cd web && npx openapi-typescript src/api/openapi.json -o src/api/schema.d.ts`.

## 확인 명령

- 서버 테스트: `cd backend && ./gradlew test` (약 2분)
- 웹: `cd web && npx tsc --noEmit -p . && npx vitest run && npx eslint src`

## 띄우기

`.claude/launch.json`에 이름이 있다. 웹은 늘 `web-fake`(3011).

| 이름 | 쓰임 |
|---|---|
| `backend-fake` | 가짜 AI. 비용 없음 |
| `backend-claude-cli` | 실제 Claude(Opus 5.5)를 기본(global) 계정의 구독 명령줄로 부른다. 개발 확인용이며 고객 요청에 쓰지 않는다. `ADCHECK_CLI_DUMP_DIR=data/cli-dump`에 지시문을 남겨 원가를 잰다 |
| `backend-claude-cli-account2` | 위와 같지만 `CLAUDE_CONFIG_DIR=$HOME/.claude-account2` 계정을 쓴다. 기본 계정 사용량이 바닥났을 때만 쓴다 |
| `backend-mailbox` | 질문·답 파일로 사람이(또는 세션이) 직접 답하는 개발용 경로 |

- 로그인은 이메일만 넣으면 된다. 확인용 데이터는 `seller@test.local` (브랜드 모닝데이, 제품 데일리 크로스백).
- 개발 DB는 `backend/data/pg-gvc` (내장 PostgreSQL, 포트 54381). 지우면 데이터가 사라진다.

## 시연 영상

- 녹화: `PLAYWRIGHT_FROM=<playwright가 설치된 폴더의 package.json> node docs/demo/record.mjs <영상 둘 폴더>` (실제 백엔드·웹이 떠 있어야 하고, 실제 Claude를 부른다). 견본 자료는 `docs/demo/samples/`(가상 브랜드).
- 편집: `python3 docs/demo/edit.py <timeline.json> <나갈 mp4>` 가 기다리는 구간을 빨리 감는다.
- 결과물: `docs/demo/adcheck-demo.mp4`, README에서 연결.

## 남은 일 (2026-11-29 기준)

PLAN.md 0장의 "아직 안 한 것"이 기준이다. 요약: 배포, 결제, OpenAI·GPU 실제 연결(선정 뒤), 상세페이지 업종별 구성, 다국어. (인스타 실측 재확인과 상세페이지 구역 편집은 2026-11-29에 했다)
