# infrastructure/content — 결과물 고치기·사진 교체·공유·내려받기·게시 연결

`content-repository.ts`가 application의 `ContentRepository`를 구현한다. API 주소와 요청·응답 처리는 이곳에 둔다.

- 공통 호출은 `../http/api.ts`, 인증은 `../auth/auth.ts`를 쓴다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`. `../http/repositories.test.ts`에서 가짜 응답으로 주요 계약을 확인한다.
