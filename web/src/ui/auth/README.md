# ui/auth — 로그인 후 틀·가입 동의

로그인한 화면의 공통 틀과 가입 동의. 로그인 상태는 `application/auth/auth-provider.tsx`, 토큰·자동 로그인·아이디 저장 구현은 `infrastructure/auth/auth.ts`에 있다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `app-shell.tsx` | 로그인 확인(없으면 /login?next=…), 동의 기록 확인(없으면 동의 창), 왼쪽 메뉴(`ui/shared/app-sidebar.tsx`) + 본문 틀, 확인 창 제공자 |
| `consent.tsx` | 동의 체크박스(전체 동의 포함)와 동의 화면. 필수 확인은 application 규칙을 쓰고 임시 저장은 하지 않음 |

- `delete-account.tsx`: 사이드바 아래 계정 메뉴에서 삭제 안내·이해 체크를 받고 계정 삭제 API를 부른 뒤 로그아웃·로그인 화면 이동. 실패하면 오류를 보여 준다.

API 호출은 `application/repositories.tsx`의 `useRepositories()`로만 한다. 로그인 상태는 `application/auth/auth-provider.tsx`, 읽기 훅은 `application/shared/use-load.ts`를 쓴다. 화면에서 HTTP·Supabase 구현을 직접 가져오지 않는다.

## 주소별 화면

| 파일 | 하는 일 |
| --- | --- |
| `login-page.tsx` | 로그인·가입 화면 (app은 조립만) |

기억한 동의의 처리 순서는 `application/auth/use-consent.ts`를 쓴다. 저장·삭제·JSON 해석은 infrastructure 구현이 맡는다.
