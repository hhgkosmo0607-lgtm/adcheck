# publishing/adapter/out/persistence

계정·게시 저장소는 UserScopedJdbc로 사용자 범위를 지킨다. OAuthStateRepository만 로그인 없는 콜백을 위해 JdbcClient를 쓴다. 중복 게시 DB 오류는 기존 충돌 문구로 바꾼다.

| 파일 | 역할 |
| --- | --- |
| `IgAccountRepository.java` | 사용자별 인스타 연결·암호화 토큰·성격·자동 게시 설정과 연결 이력 저장 |
| `OAuthStateRepository.java` | 로그인 없는 콜백의 일회용 확인값 생성·소비(10분 유효)와 웹·앱 복귀 종류 조회. JdbcClient 사용 |
| `PostRepository.java` | 사용자별 게시 접수·완료·실패·미룸 기록과 요청별 게시 여부 조회. DB 상태 문자열을 `Post.Status`로 읽고 저장 값은 유지. 중복 접수는 충돌 오류로 변환 |


코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.
