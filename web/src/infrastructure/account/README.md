# infrastructure/account — 가입 동의·계정 삭제·AI 연결 연결

`account-repository.ts`가 application의 `AccountRepository`를 구현한다. API 주소와 요청·응답 처리는 이곳에 둔다.

- 공통 호출은 `../http/api.ts`, 인증은 `../auth/auth.ts`를 쓴다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`. `../http/repositories.test.ts`에서 가짜 응답으로 주요 계약을 확인한다.

`account-repository.ts`는 `/api/ai-connections` 조회, OpenRouter 연결 시작(`returnTo=WEB`)·해제를 공통 API 클라이언트로 보낸다. `infrastructure/http/repositories.test.ts`로 인증 헤더·주소·204 응답을 확인한다.
