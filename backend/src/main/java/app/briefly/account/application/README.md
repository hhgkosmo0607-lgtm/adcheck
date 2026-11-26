# account/application — 계정 삭제

기술 구현은 [port](port)로 받는다.

| 파일 | 역할 |
| --- | --- |
| `AiConnections.java` | OpenRouter PKCE 연결 시작·완료·취소·조회·해제. AiConnectionFlowTest로 가짜 HTTP 교환과 사용자 분리 확인 |
| `DeleteAccount.java` | DB → 캐시 → 파일 → 로그인 계정 순서로 삭제하고 중간 오류는 그대로 전달 |

## 테스트

DeleteAccountTest: 순서, 각 단계의 실패 시 중단과 재시도. AccountDeletionTest: DB·파일 통합 검사.
