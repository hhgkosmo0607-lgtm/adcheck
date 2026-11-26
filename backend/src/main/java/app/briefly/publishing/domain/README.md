# publishing/domain

계정·게시 기록·OAuth 복귀 종류. 스프링·저장소·다른 업무 모듈의 domain을 쓰지 않는다. 광고 결과를 읽는 PublishText는 application에 둔다.

| 파일 | 역할 |
| --- | --- |
| `IgAccount.java` | 계정 성격·연결 상태·호출자가 준 시각 기준의 게시 가능 여부. 권한 목록은 생성 시 복사 |
| `OAuthState.java` | OAuth 확인값에 연결된 사용자·브랜드·복귀 종류 |
| `Post.java` | `Status` enum(QUEUED·PUBLISHED·FAILED)과 게시 결과 기록 |
| `ReturnTo.java` | OAuth 복귀 종류 WEB·APP |


`canPublish(now)`는 만료 시각과 같거나 지난 경우 게시를 막는다. 시각 읽기는 호출자가 맡는다. `publishing/domain/IgAccountTimeTest`로 만료 직전·정각·직후·같은 순간의 다른 시간대를 확인한다.
