# publishing/adapter/in/web

인스타 연결·조회·설정·게시 요청을 유스케이스로 넘기고 HTTP 응답을 만든다.

| 파일 | 역할 |
| --- | --- |
| `InstagramController.java` | 인스타 연결·조회·설정·게시 API, 연결 후 웹·앱 복귀, 계정·게시 응답 조립. 게시 상태는 `Post.Status.name()`으로 기존 문자열 응답 유지 |

`IgAccountView.of`는 `OffsetDateTime.now()`를 한 번 읽고 같은 시각을 `IgAccount.canPublish(now)`에 넘겨 표시 상태와 게시 가능 여부를 정한다. 연결 해제 상태가 아니면서 게시할 수 없으면 `EXPIRED`로 표시한다. 응답에 토큰은 담지 않는다. 게시 가능 조건은 도메인 `IgAccount`가 판단한다.

