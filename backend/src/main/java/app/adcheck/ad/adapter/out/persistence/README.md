# persistence — 광고 DB 저장

`RequestRepository.java`: AdRequestStore 구현. 요청 원문·브리프·상태 저장과 사용자별 목록·상세 조회. 브리프 JSON의 선택 값 `adjustment`에 장수 조절 값을 보존하며 예전 JSON에는 null을 쓴다.

`ContentRepository.java`: ContentStore 구현. 결과물·검수·사진 계획·디자인·버전·지식 확인 상태·코드가 정리한 곳(`notices`) 저장과 조회. 검수 지적은 공통 `ProblemJson`으로 읽고 써서 규칙 이름 문자열과 기존 JSON 모양을 유지한다.

UserScopedJdbc만 쓴다. 기존 SQL·JSONB 읽기와 null·누락 칸 호환을 유지한다. 마이그레이션은 바꾸지 않는다.

## 테스트

RequestToPreviewFlowTest·SubjectFlowTest: 저장·버전·예전 JSON 읽기.
UserIsolationTest·UserScopeGuardTest: 사용자 분리와 DB 접근 경계.

`JdbcRequestDataEraser.java`: 사용자 소유 요청·결과물을 잠그고 모든 제작·게시 작업과 게시 기록을 `DeletionPolicy`로 검사한다. 요청을 지우고 결과물 폴더 목록을 돌려준다. 외래키 연쇄 삭제가 버전·검수·승인·게시·예시를 지운다. 끝난 작업(하루 제작 한도를 세는 기록)·크레딧 기록·AI 사용량은 남기고 요청 연결만 비운다. 테스트: `BrandAdDeleteTest`.
