# infrastructure/request — 광고 요청·되묻기·다시 만들기·버전 연결

`request-repository.ts`가 application의 `RequestRepository`를 구현한다. API 주소와 요청·응답 처리는 이곳에 둔다. `remove`는 `DELETE /api/requests/{id}`를 보내고 204를 빈 성공, 409를 서버 안내로 처리한다.

- 공통 호출은 `../http/api.ts`, 인증은 `../auth/auth.ts`를 쓴다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`. `../http/repositories.test.ts`에서 가짜 응답으로 주요 계약을 확인한다.
