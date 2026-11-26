# web — 글 HTTP API

| 파일 | 역할 |
| --- | --- |
| `PageController.java` | 글 API 7개. 이미지·사진 주소는 `SignedUrls`로 만든다 (화면용 1시간, 내보낸 HTML의 사진은 365일) |
| `PageViews.java` | 응답 record: PageCreated·PageSummary·PageView·PageSection·PageBlock·PageReportView·PageFinding·PageDropped·PageFact·PageExported |

| 메서드·경로 | 응답 |
| --- | --- |
| `POST /api/products/{productId}/pages` | 202 `{id}`. 남의 제품 404, 사실 없음·kind 없음 400 |
| `GET /api/products/{productId}/pages` | 200 `[PageSummary]` 최신순 |
| `GET /api/pages/{id}` | 200 `PageView` |
| `PATCH /api/pages/{id}/blocks` | 200 `PageView`. 만드는 중 409, 없는 자리·빈 글 400 |
| `POST /api/pages/{id}/retry` | 202 `{id}`. 실패한 글이 아니면 409 |
| `GET /api/pages/{id}/export?format=md\|html` | 200 `{format, content}`. 검수 미통과 409, 모르는 형식 400 |
| `DELETE /api/pages/{id}` | 204 |

- 경로와 JSON 칸 이름은 [docs/page-module.md](../../../../../../../../../../docs/page-module.md) 5장 그대로다. 바꾸면 화면이 깨진다.
- `stage`는 진행 단계의 한국어 글(`PageStage.label`)이고 만드는 중에만 있다.
- `findings`의 `rule`은 NUMBER·UNKNOWN_FACT·LEFTOVER·SUPERLATIVE·MEDICAL·FORBIDDEN·EMPTY·MEANING(AI 의미 검수), `severity`는 FAIL·CHECK. 제목은 `sectionIndex` -1, 구역 제목은 `blockIndex` -1.
- OpenAPI는 `./gradlew exportOpenApi`가 `web/src/api/openapi.json`에 쓴다.

## 테스트

`flow/PageFlowTest`: 성공 응답과 400·404·409, 다른 사용자 404.

`PageController.CreatePage`에 선택 칸 `factCodes`(사실 번호 목록)·`notices`(고지 목록)가 더해졌다. `TextReviewController.java`: `POST /api/products/{id}/text-reviews` `{text, sponsored}` → `{passed, findings[{rule, severity, sentence, found, suggest, message}]}` (`PageViews.TextReviewView`). 규칙 이름에 `RETIRED_VALUE`·`MISSING_NOTICE`·`DISCLOSURE`가 더해졌다.
