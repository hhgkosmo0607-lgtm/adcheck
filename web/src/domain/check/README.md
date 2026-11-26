# domain/check — 받은 글 검수

체험단·외주가 써 온 글을 고른 제품의 확정 사실과 대조한 결과를 다룬다. 설계: [docs/store-flow.md](../../../../docs/store-flow.md) 5·6장.

| 파일 | 하는 일 |
| --- | --- |
| `types.ts` | **손으로 적은** API 타입 (`TextReviewInput`·`TextReview`·`TextFinding`). 백엔드 규격이 나오면 생성 타입으로 바꾼다 |
| `check.ts` | 요청 조립(빈 글·2만 자 초과면 보내지 않음), 응답 읽기(null 칸·모르는 심각도), 고쳐야 할 것 먼저 정렬, 요약, 이유 한 줄(규칙의 쉬운 이름 + 서버 설명), 문장 안 걸린 말 나누기(`markFound`), 원문을 걸린 문장으로 나누기(`highlight`), 글쓴이에게 보낼 수정 안내 조립(`fixGuide`: 인사 → 번호 목록(문장 → 이유 → 바꿀 값) → 마무리) |
| `check.test.ts` | 위 계산의 경계 검사 |

- 규칙 이름은 `domain/shared/review-rules.ts`를 쓴다. React·브라우저·생성 타입을 쓰지 않는다. `cd web && npm test`
