# account — 내 정보·가입 동의·계정 삭제·제작 크레딧

내 정보와 동의 HTTP API, OpenRouter AI 계정 연결, 계정 삭제, 달마다 만들 수 있는 결과물 수(제작 크레딧, [docs/credits.md](../../../../../../../docs/credits.md))를 담당한다. 사용자 키는 암호화해 보관하고 화면에는 끝 네 자리만 보낸다.

| 폴더 | 역할 |
| --- | --- |
| [domain](domain) | 동의 종류·최근 기록·약관 버전·PKCE·AI 연결 값·요금제(`Plan`)·한 달 크레딧(`CreditMonth`) |
| [application](application) | 계정 삭제·AI 연결 흐름과 외부 연결 포트, `MonthlyCredits`(shared의 `OutputCredits` 구현: 쓰기·돌려주기·이번 달 조회) |
| [adapter](adapter) | 웹 입력·동의 DB·OpenRouter 코드 교환·암호화 키·사용자 연쇄 삭제·Supabase 로그인 삭제 |
| [config](config) | 캐시·파일 구현을 포트로 연결하고 삭제 유스케이스 조립, 크레딧 설정(`CreditProperties`, `adcheck.credits`) |

동의 기록은 고치지 않고 쌓는다. 필수 동의는 약관·개인정보·만 14세 이상, 마케팅은 선택이다.
삭제 순서는 DB → 사용자 캐시 → 사용자 파일 전체 → 로그인 계정이다. 중간에 실패하면 다음 호출에서 남은 것을 마저 지운다. 같은 토큰으로 다시 들어오면 빈 사용자를 만든다. 인스타에 이미 올라간 게시물은 남는다.

## 테스트

- `ConsentTest`: 필수·선택 동의와 나이 제한
- `application/MonthlyCreditsTest`: 한국 시간 달 바뀜, 다 쓰면 등록 안 함, 돌려주기, 설정에 없는 요금제
- `flow/CreditFlowTest`: API 조회, 다 쓰면 409, 운영자 SQL로 더 주기·유료 바꾸기, 실패하면 한 번만 돌려주기, 동시에 써도 한도 안
- `ad/application/content/ConsistencyTest`: 인스타 동시 요청에서 남은 크레딧만큼만 등록
- `AccountDeletionTest`: 확인, 사용자 분리, 파일·DB 삭제, 재호출
- `application/DeleteAccountTest`: 삭제 순서·실패 중단·재시도
- `adapter/out/supabase/SupabaseAccountsTest`: 관리자 API, 404, 설정 없음 (가짜 HTTP)
