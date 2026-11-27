# app — 화면 주소

App Router 라우트. 화면 하나 = 폴더 하나. 화면은 `ui/`, 긴 상태 흐름은 `application/`에 두고 여기서는 조립만 한다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `providers.tsx` | 저장소 포트와 AuthGateway에 infrastructure 구현을 연결하는 유일한 곳 |
| `page.tsx` | `/` 서비스 소개 (로그인 전) |
| `login/page.tsx` | `/login` 로그인·가입 (아이디 저장·자동 로그인·동의) |
| `(app)/layout.tsx` | 로그인 후 화면 틀 (`ui/auth/app-shell`: 로그인 확인·동의 확인) |
| `(app)/home/page.tsx` | `/home` 홈 (다음 할 일·최근 만든 것) |
| `(app)/make/page.tsx` · `(app)/make/result/page.tsx` | `/make` 만들기 1·2단계, `/make/result` 3단계(결과 탭) |
| `(app)/store/page.tsx` | `/store` 내 저장소 (제품 목록) |
| `(app)/check/page.tsx` | `/check` 받은 글 검수 |
| `(app)/shop/page.tsx` | `/shop` 브랜드 설정 (지금 브랜드) |
| `(app)/brands/…` | `/brands`, `/brands/{id}` 예전 주소: 브랜드 목록·그 브랜드의 설정 (메뉴에서 빠짐) |
| `(app)/products/[id]/page.tsx` | `/products/{id}` 제품 저장소 (사실 목록·자료·사진·기본 정보·만든 글) |
| `(app)/new/page.tsx` | `/new` 광고 제작 한 화면 (`mode=quick`·`mode=detail`도 같은 화면). 예시에서 구성·사진과 글 배치를 함께 고름. 브랜드가 여러 개면 위에 브랜드 칩. 브랜드는 `?product=`의 브랜드 → `?brand=` → 이 브라우저에서 마지막으로 고른 브랜드 → 첫 브랜드 |
| `(app)/requests/[id]/page.tsx` | `/requests/{id}` 결과 |
| `(app)/pages/[id]/page.tsx` | `/pages/{id}` 블로그 글·상세페이지 결과 |
| `(app)/instagram/connected/page.tsx` | 인스타 연결 후 돌아오는 화면 |
| `layout.tsx · globals.css · manifest.ts · apple-icon.png` | 전체 틀(글꼴·메타·공통 스타일), 앱으로 설치(PWA: 독립 창, 시작 주소 `/home`, 이름 애드체크, 주색·배경색) 설정·아이콘. 서비스 워커는 없다 |

## 규칙·주의

- `(app)`은 주소에 안 나오는 묶음 폴더 (로그인 필요한 화면)

- 제품 관리 화면은 제품 장르를 장점 편집기에 넘겨 알맞은 근거 칩을 보여 준다.

API 호출은 `application/repositories.tsx`의 `useRepositories()`로만 한다. 로그인 상태는 `application/auth/auth-provider.tsx`, 읽기 훅은 `application/shared/use-load.ts`를 쓴다. 화면에서 HTTP·Supabase 구현을 직접 가져오지 않는다.

`providers.tsx`에서 가입 동의 임시 저장과 브라우저 기능 구현도 application 포트에 연결한다.

`(app)/account/ai/page.tsx`는 로그인 보호를 받는 AI 연결 화면을 조립한다. 상태·결과 안내와 연결·해제는 ui/account가 맡는다.
