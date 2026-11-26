# publishing

인스타 연결·수동 게시·자동 게시. 규칙·유스케이스·입출력 어댑터·조립을 나눈다. API 이름과 문구, 저장·알림 순서는 유지한다.

- [adapter/](adapter)
- [application/](application)
- [config/](config)
- [domain/](domain)

테스트: `publishing/application/PublishTextTest`(5개), `publishing/adapter/out/instagram/InstagramClientTest`(로컬 가짜 서버), `publishing/application/InstagramFlowTest`(가짜 API로 연결·게시·자동 게시·알림·오류 흐름). `architecture/ArchitectureTest`·`architecture/ModuleCycleTest`·`platform/common/UserScopeGuardTest`로 계층과 사용자 범위를 확인한다.

## 규칙·주의

- 인스타그램 로그인 방식이다. 페이스북 계정·페이지는 쓰지 않는다.
- 권한은 기본 정보 읽기·콘텐츠 게시 두 개다. 설정 이름 `INSTAGRAM_*`는 유지한다.
- 브랜드 하나에 계정 하나. 같은 인스타 계정을 여러 브랜드에 연결할 수 있지만 연결은 브랜드마다 따로다.
- `returnTo=APP`이면 서버 설정 `briefly.instagram.app-return-url`로 돌아간다 (기본 `briefly://instagram/connected`).
- 한도 오류는 한 시간 뒤 다시 시도하고, 26번 미룬 뒤에도 한도면 기존 실패 문구로 끝낸다. 주소 조회만 실패하면 게시는 성공으로 둔다.
- 저장 → 자동 게시 접수 → 광고 완성 알림 순서를 유지한다. 게시 완료·실패 알림은 notification의 PostNotifier 구현이 맡는다.
- 게시물은 API로 지울 수 없다. 시험 게시물은 인스타 앱에서 지운다. 다른 사람 계정에 게시하려면 메타 앱 검수·비즈니스 인증이 필요하다 (그전에는 테스터 계정만).
- 광고는 `ad.application.api.PublishableAds`, 브랜드 소유권은 `catalog.application.api.BrandDirectory`로 읽는다. 토큰 자동 갱신 기능은 아직 없다.
