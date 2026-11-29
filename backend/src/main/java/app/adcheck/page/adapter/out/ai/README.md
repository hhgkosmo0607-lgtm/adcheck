# ai — 글 쓰기·고치기·의미 검수

| 파일 | 역할 |
| --- | --- |
| `PagePrompts.java` | 지시문([`resources/prompts/page`](../../../../../../../resources/prompts/page))을 읽고 제품·사실 목록·글을 사용자 글로 조립. 쓰기·고치기는 `Stage.COPY`, 의미 검수는 `Stage.REVIEW` 모델을 쓴다 |
| `PageWriter.java` | `PageWriterAi` 구현. `LlmClient` 호출 → `LlmJson.parse` → 글 값. 모르는 구역·블록 이름은 기본값으로 읽는다 |

- AI 답을 믿을지는 여기서 정하지 않는다. 사실 잠금과 규칙 검수가 걸러 낸다.
- 사용자 글 첫 줄 `# 페이지 작업: WRITE_BLOG|WRITE_DETAIL|REPAIR|REVIEW`는 호출 종류 표시다. 테스트의 가짜 AI(`support/DemoPageAi`)가 이 줄과 사실 줄 모양(`- fact_01: 내용 (근거: …)`)을 읽으므로 함께 고친다.
- JSON이 깨진 답은 `LlmException`(재시도 대상)으로 올라간다.

## 테스트

`flow/PageFlowTest`(가짜 AI로 전체 흐름). 실제 AI로 문장 품질을 보는 테스트는 아직 없다.
