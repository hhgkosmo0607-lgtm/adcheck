# web — 화면

Next.js 16 (App Router, TypeScript, Tailwind 4). 백엔드 API를 부르는 화면만 있고, 제작·검수·렌더링은 모두 백엔드가 한다.
폴더 지도: [src/README.md](src/README.md) · 전체 안내: [루트 README](../README.md)

## 바로 돌려보기

백엔드를 먼저 띄운다 (키 없이: 내장 PostgreSQL·가짜 로그인·가짜 AI).

```bash
cd backend && ./gradlew bootTestRun
```

```bash
cd web
npm install
npm run dev        # http://localhost:3000
```

이메일만 넣고 로그인 → 내 저장소에 제품 추가 → 자료(문서·판매 링크)·사진을 넣고 사실 확정 → 만들기(제품 → 내용 구성 → 결과물: 인스타 광고·블로그 글·상세페이지) → 받은 글 검수. 흐름 설계: [docs/store-flow.md](../docs/store-flow.md)

화면에 보이는 서비스 이름은 **애드체크(AdCheck)**다 (`src/domain/shared/navigation.ts`). 저장 키는 `adcheck.*`, 서버 패키지는 `app.adcheck`다 (예전 이름 Briefly에서 2026-11-29에 바꿨다). 색·모서리 토큰은 `src/app/globals.css` 한 곳에 있다(흰 바탕 + 파랑 하나, 상태 색은 검수 뜻으로만).

| 명령 | 하는 일 |
| --- | --- |
| `npm run dev` | 개발 서버 (localhost:3000) |
| `npm run build` | 배포용 빌드 (`.next/standalone`). Supabase 값·API 주소가 비었거나 localhost면 실패한다. 확인만 할 때는 `ADCHECK_BUILD_CHECK_ONLY=1 npm run build`. 배포: [docs/deploy.md](../docs/deploy.md) |
| `npm run lint` | ESLint·계층 의존 방향 검사 |
| `npm test` | Vitest: domain 규칙·application 조회 훅·infrastructure 응답 계약·ui 화면 상태 검사 |
| `ADCHECK_BUILD_CHECK_ONLY=1 npx next typegen` | TypeScript 검사에 필요한 경로 타입 생성 (typegen도 설정을 운영 빌드로 읽어 운영 값 검사에 걸리므로 확인용 변수를 준다) |
| `npm run gen:api` | 자바 규격 → `src/api/openapi.json` → `src/api/schema.d.ts` (백엔드 규격이 바뀌면 실행) |

## 환경 변수

[`.env.example`](.env.example)을 `.env.local`로 복사해서 쓴다 (`.env*`는 커밋하지 않음).

| 변수 | 뜻 |
| --- | --- |
| `NEXT_PUBLIC_API_URL` | 백엔드 주소 (기본 `http://localhost:8080`) |
| `NEXT_PUBLIC_SUPABASE_URL` · `NEXT_PUBLIC_SUPABASE_ANON_KEY` | Supabase 로그인. 비워 두면 로컬 개발용 가짜 로그인(백엔드 `bootTestRun`의 `/api/public/dev/login`) |

## 폴더

```
src/app/        화면 주소(라우트). 얇게 두고 기능 컴포넌트를 불러 쓴다
src/domain/     순수 계산·업무 값·라벨·예시 자료
src/application/ 기능별 저장소 포트·로그인 상태·화면 동작 훅
src/infrastructure/ API·로그인·저장 포트 구현
src/ui/         기능별 화면 조각·공통 UI (auth·brand·product·make·check·page·ad-create·ad-result·home·shared)
src/api/        자동 생성 타입 (손대지 않음, npm run gen:api)
```

domain에는 생성 타입·React·브라우저 API를 넣지 않는다. 자세한 규칙은 [src/README.md](src/README.md).

## PWA (홈 화면에 추가)

- `src/app/manifest.ts`: 이름 "애드체크", 시작 주소 `/home`, 독립 창(standalone), 주색 `#1857f0`·배경색 흰색(`domain/shared/navigation.ts`). 서비스 워커는 두지 않는다
- 아이콘: `public/icons/`(192·512, 마스커블 512), 아이폰용 `src/app/apple-icon.png`(180)
- 아이폰은 사파리 '홈 화면에 추가'로 바로 된다. 안드로이드 설치는 HTTPS 배포 후
- 결과 화면의 사진에 저장·인스타로 보내기(`ui/ad-result/share-images.tsx`)는 폰 공유 창을 쓴다. 보안 연결에서만 동작하므로 **실제 폰 확인은 HTTPS 배포 후**. 공유를 지원하지 않는 브라우저에서는 버튼을 숨긴다
- 웹 푸시는 후속

## 규칙·주의

- 이 Next.js 버전은 학습 데이터와 다를 수 있다: 코드를 쓰기 전에 `node_modules/next/dist/docs/`를 확인 ([AGENTS.md](AGENTS.md))
- API 타입은 손으로 쓰지 않는다. 백엔드 규격을 고치고 `npm run gen:api`. 예외: 아직 규격에 없는 page·내 저장소·받은 글 검수 API는 파일 맨 위에 "백엔드 규격이 나오면 생성 타입으로 바꾼다"고 적은 손 타입을 쓴다 (`src/README.md`의 "화면 흐름")

개발 도구 설정: `eslint.config.mjs`는 계층 방향과 domain·application·infrastructure·ui의 같은 계층 내 기능 경계를 검사한다. 다른 기능 내부 참조는 오류이며 공통은 shared에 둔다. 기존 참조와 저장소→공통 HTTP 참조(`infrastructure/page` 포함)만 정확한 파일 쌍으로 예외를 두고, 새 기능 폴더도 자동 검사한다. `vitest.config.ts`는 node 환경·`@/` 별칭·domain/application/infrastructure/ui 테스트 경로를 정한다. 새 작업 폴더에서 `LayoutProps`가 없으면 `npx next typegen` 후 타입 검사를 실행한다.

웹 구조: [src/application](src/application/README.md)은 포트·로그인 상태·화면 동작 훅, [src/infrastructure](src/infrastructure/README.md)는 HTTP·로그인·사진 색 읽기 구현을 맡는다. `vitest.config.ts`는 domain 규칙·application 조회 훅·infrastructure 응답 계약·ui 화면 상태 테스트를 함께 실행한다.

ui·application·domain의 localStorage·sessionStorage 직접 접근(전역·객체 속성·문자열 속성)을 ESLint로 막는다. 브라우저 기능은 application 포트와 infrastructure 구현으로 나눈다.


| 파일 | 맡는 일 |
| --- | --- |
| `kind-spread-baseline.txt` | domain 밖에서 업무 종류 값을 직접 비교하는 곳 기준 목록 (`architecture.test.ts`가 읽음) |
| `eslint.config.mjs` | 계층 의존과 제작 화면의 직접 APP·MIXED·PHOTO_ONLY·APP_SHOWCASE 비교를 제한. 표시 전용 분기는 대상 밖 |

`architecture.test.ts`는 실제 ESLint 설정으로 제작 화면의 직접·반대쪽 종류 비교와 계산 속성 저장 접근을 막고 정책 위임·표시용 비교를 허용하는지 확인한다. 또 서버 규격(`src/api/openapi.json`)의 모든 업무 종류 값을 domain 밖에서 직접 비교하는 곳을 `kind-spread-baseline.txt`(파일: 값)와 맞춰 보고, 새로 퍼지면 실패한다. 새 줄은 먼저 domain 정책 함수로 모을 수 있는지 본다.

`vitest.config.ts`는 계층별 테스트와 저장소 루트의 구조 규칙 테스트를 실행한다.
