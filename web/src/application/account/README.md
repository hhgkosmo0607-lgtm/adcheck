# application/account — 가입 동의·계정 삭제·AI 연결 포트

`ports.ts`에 화면이 쓰는 `AccountRepository` 인터페이스를 둔다. API 주소·HTTP 메서드·구현은 모른다.

- 생성 API 규격은 `import type`으로만 사용한다 (CA-6 예외).
- 화면은 `useRepositories().account`로 사용한다. 구현은 `app/providers.tsx`에서 넣는다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.

`ports.ts`의 aiConnections·connectAi·disconnectAi는 키 원문 없이 조회·연결 시작·해제를 제공한다.

`ports.ts`의 credits는 이번 달 제작 크레딧(`GET /api/me/credits`)을 읽는다. `use-credits.ts`의 `useCredits(deps)`가 왼쪽 메뉴와 만들기 2단계에 같은 조회를 준다.
