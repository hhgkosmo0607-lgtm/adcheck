# application/request — 광고 요청·되묻기·다시 만들기·버전 포트

`ports.ts`에 화면이 쓰는 `RequestRepository` 인터페이스를 둔다. `remove({id})`로 요청과 모든 버전을 삭제한다. API 주소·HTTP 메서드·구현은 모른다.

- 생성 API 규격은 `import type`으로만 사용한다 (CA-6 예외).
- 화면은 `useRepositories().request`로 사용한다. 구현은 `app/providers.tsx`에서 넣는다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.

## 화면 동작

| 파일 | 하는 일 |
| --- | --- |
| `use-request-progress.ts` | 제작 중(QUEUED/RUNNING) 조회가 끝난 뒤 2초 후 다시 조회·끝나거나 요청이 바뀌거나 화면을 나가면 정리 |
