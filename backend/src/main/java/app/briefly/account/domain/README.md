# account/domain — 동의 값

프레임워크 없이 동의 종류와 버전을 둔다.

| 파일 | 역할 |
| --- | --- |
| `AiConnection.java` | 조회용 연결 상태·키 끝 네 자리·연결/사용 시각 |
| `AiReturnTo.java` | 웹·앱 복귀 주소 선택 |
| `AiOAuthState.java` | 연결 사용자·PKCE 검증값·복귀 대상. 문자열 표현에는 비밀값을 숨김 |
| `Pkce.java` | 독립적인 state·검증값과 S256 해시 만들기. PkceTest로 표준 해시·무작위 값 확인 |
| `Kind.java` | 약관·개인정보·나이·마케팅 동의 종류 |
| `Latest.java` | 종류별 최근 동의 버전과 동의 여부 |
| `ConsentVersions.java` | 현재 이용약관·개인정보처리방침 버전 |
