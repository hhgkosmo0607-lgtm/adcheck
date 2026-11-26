# account/adapter/out/supabase — 로그인 계정

관리자 API를 쓴다. Supabase 주소나 키가 없으면 호출을 건너뛴다.

| 파일 | 역할 |
| --- | --- |
| `SupabaseAccounts.java` | LoginAccounts 구현. 로그인 계정 삭제, 404는 이미 삭제된 것으로 처리 |

## 테스트

SupabaseAccountsTest: 가짜 HTTP 요청·404·설정 없음.
