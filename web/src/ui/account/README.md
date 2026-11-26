# ui/account — AI 계정 연결

`ai-connection-page.tsx`는 로그인한 `/account/ai` 화면이다. 조회·연결·해제는 account 포트, 외부 이동은 browser 포트를 쓴다. 끊기는 공통 확인 창을 거치고 성공 뒤 다시 읽는다. 결과 쿼리는 Suspense 안에서 읽으며 상태별 문구는 domain/account가 고른다.

`ai-connection-page.test.ts`는 미연결·연결·확인 필요 표시, 연결 주소 이동, 끊기 확인·취소, 콜백 안내, 중복 요청·실패 처리를 확인한다. `cd web && npx next typegen && npx tsc --noEmit && npm run lint && npm test`.
