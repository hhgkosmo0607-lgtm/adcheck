# application/page — 블로그 글·상세페이지 포트와 화면 동작

| 파일 | 하는 일 |
| --- | --- |
| `ports.ts` | `PageRepository`: 만들기·목록·조회·블록 고치기/지우기·구역 순서/지우기/사진·다시 만들기·내보내기·지우기. 타입은 `domain/page/types.ts`(손으로 적음) |
| `use-page-progress.ts` | 결과물 조회. 만드는 중(QUEUED/RUNNING)이면 조회가 끝난 2초 뒤 다시 읽고, 끝나거나 화면을 나가면 멈춘다 |
| `use-made-pages.ts` | 만들기 결과 화면: 여러 글을 한 번에 읽고, 만드는 중인 글만 2초마다 다시 읽는다. 끝난 글은 다시 읽지 않아 고친 내용을 덮지 않는다 |
| `use-page-editor.ts` | 블록 글 고치기·지우기·검수 제안(found→suggest) 적용, 구역 한 칸 옮기기·지우기·사진 바꾸기. 응답 `PageView`로 화면을 바꾼다. 처리 중 겹친 요청은 보내지 않는다 |
| `use-page-export.ts` | 내보내기 실행. 검수 미통과이거나 서버가 409를 주면 막힌 것으로 본다. 복사·내려받기는 `browser` 포트로 보낸다 |
| `use-page-editor.test.ts` | 제안 적용의 PATCH 본문, 안 바뀐 글 생략, 실패·겹친 요청, 구역 옮기기 순서·끝에서 막기, 같은 사진 생략 |

화면은 `useRepositories().page`로 쓴다. 구현은 `app/providers.tsx`에서 넣는다.
