# infrastructure/auth — 로그인 구현

`auth.ts`가 `AuthGateway`를 구현한다. Supabase 설정이 있으면 이메일·비밀번호 로그인, 없으면 개발용 로그인을 쓴다.

- 자동 로그인 여부에 따라 localStorage·sessionStorage를 고르고 아이디 저장을 따로 관리한다.
- `getSession`·`refreshSession`은 HTTP 인증 헤더와 401 갱신에도 쓴다.
- `app/providers.tsx`에서 gateway로 주입한다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`. 실제 Supabase·개발 서버 접속 시험은 따로 한다.

`pending-consent.ts`: 이메일 인증을 기다리는 가입 동의를 저장하고 한 번 꺼낸다. JSON이 깨졌거나 저장이 차단되면 동의를 다시 받는다. `pending-consent.test.ts`: 서버 확인 순서·한 번 저장·저장 차단·잘못된 JSON·조회와 저장 실패 시험.

`pending-consent.test.ts`의 가짜 계정 저장소는 AI 계정 연결 메서드(`aiConnections`·`connectAi`·`disconnectAi`)도 갖춘다.
