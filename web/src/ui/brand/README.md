# ui/brand — 브랜드

브랜드 만들기와 설정 화면의 부품.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `brand-onboarding.tsx` | 첫 브랜드 만들기 (이름만) |
| `brand-form.tsx` | 기본 정보·금지 표현 |
| `logo-uploader.tsx` | 로고 올리기·삭제 |
| `instagram-panel.tsx` | 인스타 연결·다시 연결·해제, 계정 성격, 자동 게시 켜기 |

API 호출은 `application/repositories.tsx`의 `useRepositories()`로만 한다. 로그인 상태는 `application/auth/auth-provider.tsx`, 읽기 훅은 `application/shared/use-load.ts`를 쓴다. 화면에서 HTTP·Supabase 구현을 직접 가져오지 않는다.

## 주소별 화면

| 파일 | 하는 일 |
| --- | --- |
| `brands-page.tsx` | 브랜드 목록 화면. 왼쪽 표시는 `domain/brand/brand-mark.ts`가 고른다 (로고가 있으면 흰 바탕 네모 안 로고, 없으면 대표 색) |
| `brand-settings-page.tsx` | 브랜드 설정·삭제 확인, 성공 뒤 브랜드 목록으로 이동 |
| `instagram-connected-page.tsx` | 인스타 연결 결과 화면 |

`instagram-panel.tsx`는 연결 주소로 이동할 때 browser 포트를 쓴다.

- 브랜드가 있는 목록·설정 화면 제목은 “브랜드 관리”다. 등록 직후에도 같은 제목을 쓰고 환영 안내는 유지한다. 브랜드가 없으면 첫 브랜드 만들기를 보여 준다.

`logo-uploader.tsx`는 한 장 15MB·자동 축소 안내와 투명 PNG 권장을 보인다. 공통 업로드 경로에서 PNG 투명도를 보존한다.
