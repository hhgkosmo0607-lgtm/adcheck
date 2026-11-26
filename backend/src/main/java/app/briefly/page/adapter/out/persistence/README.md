# persistence — 글 DB 저장

`PageRepository.java`: `PageStore` 구현. `pages` 표(V30)를 `UserScopedJdbc`로만 읽고 쓴다. 초안(`draft`)·검수 결과(`report`)·뺀 글(`dropped`)·이미지 경로(`images`)·옵션(`options`)은 jsonb이고 도메인 record를 그대로 JSON으로 옮긴다. `title` 칸은 목록 표시용으로 초안 제목을 함께 적는다.

## 테스트

`flow/PageFlowTest`(저장·조회·사용자 분리), `flow/DbCommentsTest`(표·칸 설명), `platform/common/UserScopeGuardTest`.
