# application — 글 유스케이스

스프링·DB·JSON을 쓰지 않는다. 바깥 일은 [port](port)와 `shared`의 포트, 광고 재료는 `ad.application.port.CatalogReader`로 한다. Bean은 [config](../config)에서 만든다.

| 파일 | 역할 |
| --- | --- |
| `PageRequests.java` | 만들기 요청(남의 제품 404, 사실이 없으면 400) → 글 저장 + `JobKind.PAGE` 작업 등록(payload `pageId`). 실패한 글 다시 만들기(실패가 아니면 409), 삭제(DB 뒤 파일 폴더 정리) |
| `MakePage.java` | 제작 흐름: 쓰기 → 구역 정리 → 사실 잠금 → 규칙 검수 → 걸린 블록만 한 번 다시 쓰기 → 그래도 걸리면 빼기 → AI 의미 검수 → 그리기 → 저장. AI 사용량은 성공·실패 모두 `AiUsageStore`에 기록 (요청·결과물 번호는 없고 제품 번호만) |
| `EditPage.java` | 블록 하나 고치기·지우기 (다 만든 글만, 아니면 409). 규칙 검수를 다시 돌리고 상세페이지는 다시 그린다. 사실 잠금은 다시 하지 않는다 (사람이 고친 글은 지우지 않고 검수표로 알린다) |
| `PageQueries.java` | 조회(사실 목록·사진 경로 포함), 목록(최신순), 내보내기(md·html, 통과 못 했으면 409, 모르는 형식 400) |
| `PageMaterials.java` | `AdContext` → 검수 근거(`Grounds`)·제품 정보·대표색. 제작과 고치기가 같은 근거를 쓴다 |
| `PageImages.java` | 구역에 붙은 사진을 읽어 그리고 저장한다. 블로그는 빈 목록 |

## 주의

- AI 의미 검수가 실패해도(장애·한도) 글은 완성하고, 검수를 못 했다는 CHECK를 남긴다. 쓰기·고치기의 실패는 그대로 던져 작업 대기열이 재시도·실패 처리한다.
- 같은 작업이 다시 와도 처음부터 다시 만들어 덮어쓴다.
- 사용자가 고친 뒤에도 AI 의미 검수 표시는 인용한 문장이 글에 남아 있을 때만 이어 간다.

## 테스트

`page/application/MakePageTest`(가짜 포트), `flow/PageFlowTest`(API 전체).
