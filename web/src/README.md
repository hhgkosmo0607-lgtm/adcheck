# 화면 폴더 지도 (`web/src`)

Next.js 16(App Router). 계산은 `domain/`, API·로그인 구현은 `infrastructure/`, 포트·세션·화면 동작 훅은 `application/`에 둔다. 화면 조각은 `ui/`에 둔다.

## 폴더

| 폴더 | 하는 일 |
| --- | --- |
| [`domain/`](domain) | 순수 계산·업무 값·라벨·예시 자료 |
| [`application/`](application) | 기능별 저장소 포트·로그인 상태·화면 동작 훅 |
| [`infrastructure/`](infrastructure) | API·로그인·저장 포트 구현 |
| [`ui/`](ui) | 기능별 화면 조각·공통 UI |
| [`app/`](app) | 화면 주소(라우트). 얇게 두고 기능 컴포넌트를 불러 쓴다 |
| [`ui/auth/`](ui/auth) | 로그인 후 화면 틀(왼쪽 메뉴 + 본문), 가입 동의 |
| [`ui/brand/`](ui/brand) | 브랜드 설정(말투·쓰지 않을 표현·필수 고지·로고·색·인스타 연결) |
| [`ui/product/`](ui/product) | 내 저장소, 제품 저장소(사실 목록·자료·사진·기본 정보) |
| [`ui/make/`](ui/make) | 만들기 1·2단계 (제품 고르기, 내용 구성) |
| [`ui/check/`](ui/check) | 받은 글 검수 |
| [`ui/ad-create/`](ui/ad-create) | 광고 제작 (간편 모드, 장르·장수·말투·색) |
| [`ui/ad-result/`](ui/ad-result) | 결과 화면 (되묻기, 진행, 미리보기, 문장 고치기, 버전, 게시, 공유) |
| [`ui/home/`](ui/home) | 소개 화면, 홈(다음 할 일·최근 만든 것) |
| [`ui/page/`](ui/page) | 블로그 글·상세페이지 결과 화면 (보기·고치기·검수표·내보내기), 만들기 3단계 결과 탭 |
| [`ui/shared/`](ui/shared) | 공통 버튼·확인 창·로고·왼쪽 메뉴·소개 화면 머리글 |
| [`api/`](api) | 자동 생성 타입 (손대지 않음) |

## 의존 방향

`eslint-plugin-boundaries`가 아래 방향을 오류로 막는다.

| 계층 | 가져올 수 있는 것 |
| --- | --- |
| domain | domain |
| application | domain, application |
| infrastructure | domain, application, infrastructure, api |
| ui | ui, application, domain |
| app | domain, application, ui, app (`providers.tsx`만 infrastructure 조립 허용) |
| api | api |

application·ui·app은 `api/schema.d.ts`의 생성 규격을 `import type`으로만 쓸 수 있다 (CA-6 예외).

domain은 React·Next.js·Supabase·openapi-fetch·fetch·브라우저 API를 쓰지 않는다. 생성 타입도 가져오지 않고 같은 모양의 값 타입을 직접 둔다.

`cd web && npm test`로 domain 규칙과 infrastructure 응답 계약 테스트를 node 환경에서 실행한다. 새 작업 폴더에서 `LayoutProps`가 없으면 `npx next typegen` 후 `npx tsc --noEmit`을 실행한다.

## 규칙·주의

- 이 Next.js 버전은 학습 데이터와 다를 수 있다: 코드를 쓰기 전에 `node_modules/next/dist/docs/`를 확인 ([web/AGENTS.md](../AGENTS.md))
- 새 파일은 kebab-case.tsx, 컴포넌트는 PascalCase

- `useEffect` 콜백은 중괄호 본문으로 쓴다. 정리가 필요할 때만 본문에서 정리 함수를 반환한다. `scrollIntoView()` 등의 실행 결과(Promise 포함)를 그대로 반환하지 않는다. 현재 ESLint 구성에는 이 실수만 전용으로 잡는 규칙이 없어 문서 규칙으로 둔다.

## 화면 흐름 (docs/store-flow.md)

왼쪽 메뉴: 홈(`/home`) · 만들기(`/make` → `/make/result`) · 내 저장소(`/store` → `/products/{id}`) · 받은 글 검수(`/check`), 아래에 브랜드 설정(`/shop`)·AI 연결·로그아웃·계정 삭제. 화면에서도 서버와 같이 "브랜드"라고 부른다 (한때 "가게"라고 불렀다). 예전 주소(`/brands`, `/new`, `/pages/{id}`, `/requests/{id}`)는 메뉴에서 빠졌지만 그대로 열린다.

아직 생성 규격에 없는 API는 손으로 적은 타입을 쓴다: `domain/product/store-types.ts`(사실의 새 칸·값이 다른 짝·문서), `domain/check/types.ts`(받은 글 검수), `domain/page/types.ts`(page, `factCodes`·`notices`), 브랜드의 `requiredNotices`(`domain/shop/shop.ts`·`application/brand/ports.ts`). 백엔드 규격이 나오면 생성 타입으로 바꾼다.
