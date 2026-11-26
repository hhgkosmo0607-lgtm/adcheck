# publishing/application/port

게시가 바깥에 기대는 것의 인터페이스. 인스타 JSON·DB·암호화 대신 이곳의 값과 오류만 주고받는다 (구현은 `adapter/out`, 알림은 `notification`).

| 파일 | 역할 |
| --- | --- |
| `InstagramGateway.java` | 인스타 API: 로그인·토큰·내 계정·캐러셀 게시·게시물 주소·최근 게시물 찾기(`RecentPost`, 게시 결과가 애매할 때 중복 게시 막기) |
| `InstagramException.java` | 인스타 오류 종류: AUTH·PERMISSION·RATE_LIMIT(한도, 1시간 뒤 다시)·MEDIA·APP_BLOCKED·NETWORK·RESTRICTED(활동 제한, 미루지 않음, 이미 올라갔을 수 있음)·OTHER |
| `IgAccountStore.java` | 연결한 인스타 계정 저장 (암호화한 토큰·상태·자동 게시) |
| `PostStore.java` | 게시 기록 (진행 중·미룸·게시됨·실패) |
| `OAuthStateStore.java` | 인스타 연결 중 잠깐 쓰는 확인 값 (웹·앱 어디로 돌아갈지 포함) |
| `TokenVault.java` | 인스타 토큰 암호화·풀기 |
| `CardImageLinks.java` | 인스타가 가져갈 카드 이미지의 서명 공개 주소 |
| `PostNotifier.java` | 게시 완료·실패 알림 (`notification`이 구현) |
