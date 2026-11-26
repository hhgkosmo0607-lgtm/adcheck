# platform/security — 로그인 확인

요청마다 Supabase 로그인 토큰(JWT)을 검증하고, 토큰의 사용자 ID를 컨트롤러 파라미터 `shared.domain.UserId`로 넣어 준다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `AiCallerFilter.java` | 인가 뒤 JWT 사용자를 AiCaller에 넣고 요청 종료·예외 때 제거. AiCallerFilterTest로 검사 |
| `SecurityConfig.java` | 인증 규칙(`/api/public/**`만 로그인 없이), JWT 검증기(JWKS 또는 비밀키), CORS 허용 주소 |
| `CurrentUserResolver.java` | 컨트롤러의 `UserId` 파라미터를 토큰의 `sub`로 채움. 처음 보는 사용자는 `users`에 만들고, 계정을 지우면 기억을 지운다(`forget`) |

## 규칙·주의

- 로그인 없이 열리는 주소는 `/api/public/**`(서명 파일, 인스타·OpenRouter 콜백)뿐이다. 새 공개 주소를 만들면 이유를 남긴다
- CORS 허용 주소는 `briefly.web-origin`과 `briefly.cors-extra-origins`(로컬 시험용)

## 테스트

- `platform/common/UserIsolationTest` 토큰 없으면 401, 다른 사용자 데이터 안 보임
