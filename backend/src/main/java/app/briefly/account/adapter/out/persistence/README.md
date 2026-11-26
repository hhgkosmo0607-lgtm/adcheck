# account/adapter/out/persistence — DB

연결 정보와 사용자 데이터는 UserScopedJdbc로 접근한다. 로그인 없는 콜백의 state 소비와 만료 정리만 JdbcClient를 쓰며 UserScopeGuardTest의 경로 허용 목록으로 제한한다. 연결 해제는 대기 중 state도 지운다.

| 파일 | 역할 |
| --- | --- |
| `AiConnectionRepository.java` | AiConnectionStore·platform의 UserAiKeys 구현. TokenCipher로 암호화, 끝 네 자리만 조회. 키 거절 상태·사용 시각은 같은 암호문 버전일 때만 수정 |
| `AiOAuthStateRepository.java` | 사용자·OPENROUTER 제공자·10분 유효 기간을 검사하고 state·검증값을 원자적으로 소비 |
| `ConsentRepository.java` | ConsentStore 구현. 동의 추가와 종류별 최근 동의 조회 |
| `JdbcUserDataEraser.java` | users 한 행을 지워 연결된 데이터를 cascade로 삭제 |

## 테스트

ConsentTest·AccountDeletionTest로 DB 흐름 확인.
