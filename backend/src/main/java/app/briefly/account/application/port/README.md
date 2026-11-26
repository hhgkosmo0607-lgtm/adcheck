# account/application/port — 외부 연결

삭제와 동의에 필요한 역할을 정의한다.

| 파일 | 역할 |
| --- | --- |
| `AiConnectionStore.java` | 사용자 연결 조회·암호화 저장·해제 |
| `AiOAuthStates.java` | PKCE 상태 저장과 일회용 소비 |
| `OpenRouterOAuth.java` | 인증 주소 만들기·코드를 키로 교환 |
| `ConsentStore.java` | 동의 이력을 추가하고 종류별 최근 기록 조회 |
| `UserDataEraser.java` | 사용자 DB 행과 연쇄 데이터를 지우고 삭제 행 수 반환 |
| `CurrentUserCache.java` | 삭제한 사용자 ID를 로그인 캐시에서 제거 |
| `UserFiles.java` | 사용자 ID에 속한 파일 전체 삭제 |
| `LoginAccounts.java` | 로그인 계정 삭제. 이미 없으면 성공, 설정이 없으면 false |
