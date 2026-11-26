# app — 화면 주소

App Router 라우트. 화면 하나 = 폴더 하나. 화면은 `ui/`, 긴 상태 흐름은 `application/`에 두고 여기서는 조립만 한다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `providers.tsx` | 저장소 포트와 AuthGateway에 infrastructure 구현을 연결하는 유일한 곳 |
| `page.tsx` | `/` 서비스 소개 (로그인 전) |
| `login/page.tsx` | `/login` 로그인·가입 (아이디 저장·자동 로그인·동의) |
| `(app)/layout.tsx` | 로그인 후 화면 틀 (`ui/auth/app-shell`: 로그인 확인·동의 확인) |
| `(app)/home/page.tsx` | `/home` 현황판 |
| `(app)/brands/…` | `/brands`, `/brands/{id}` 브랜드 등록·설정 |
| `(app)/products/[id]/page.tsx` | `/products/{id}` 제품 관리 |
| `(app)/new/page.tsx` | `/new` 광고 제작 한 화면 (`mode=quick`·`mode=detail`도 같은 화면). 예시에서 구성·사진과 글 배치를 함께 고름. 브랜드가 여러 개면 위에 브랜드 칩. 브랜드는 `?product=`의 브랜드 → `?brand=` → 이 브라우저에서 마지막으로 고른 브랜드 → 첫 브랜드 |
| `(app)/requests/[id]/page.tsx` | `/requests/{id}` 결과 |
| `(app)/pages/[id]/page.tsx` | `/pages/{id}` 블로그 글·상세페이지 결과 |
| `(app)/instagram/connected/page.tsx` | 인스타 연결 후 돌아오는 화면 |
| `layout.tsx · globals.css · manifest.ts · apple-icon.png` | 전체 틀(글꼴·메타·공통 스타일), 홈 화면에 추가(PWA) 설정·아이콘 |

## 규칙·주의

- `(app)`은 주소에 안 나오는 묶음 폴더 (로그인 필요한 화면)

- 제품 관리 화면은 제품 장르를 장점 편집기에 넘겨 알맞은 근거 칩을 보여 준다.

API 호출은 `application/repositories.tsx`의 `useRepositories()`로만 한다. 로그인 상태는 `application/auth/auth-provider.tsx`, 읽기 훅은 `application/shared/use-load.ts`를 쓴다. 화면에서 HTTP·Supabase 구현을 직접 가져오지 않는다.

`providers.tsx`에서 가입 동의 임시 저장과 브라우저 기능 구현도 application 포트에 연결한다.

`(app)/account/ai/page.tsx`는 로그인 보호를 받는 AI 연결 화면을 조립한다. 상태·결과 안내와 연결·해제는 ui/account가 맡는다.
