# 백엔드 패키지 지도 (`app.adcheck`)

Spring Boot 앱 하나가 API 서버와 작업 처리(엔진·렌더러·게시)를 함께 한다. 패키지는 **기능별**로 나누고, 기능이 아닌 공통 인프라는 `platform/`에 모은다.

## 패키지

| 패키지 | 하는 일 |
| --- | --- |
| [`ad/`](ad) | 광고 요청·제작·결과물 편집·조회, 순수 값·규칙, 포트와 HTTP·작업·DB·파일·AI 구현 |
| [`shared/`](shared) | 프레임워크 없이 함께 쓰는 사용자 ID·업무 오류·작업 상태·재시도 실패 계약 |
| [`platform/`](platform) | 공통 인프라: 로그인 확인(security), 사용자 분리·오류(common), 설정(config), 암호화(crypto), 파일 저장소(storage), 작업 대기열(job) |
| [`account/`](account) | 내 정보·동의 API, 동의 값·저장 포트, DB → 캐시 → 파일 → 로그인 계정 삭제 |
| [`catalog/`](catalog) | 브랜드·제품·장점(사실의 상태·출처·값 비교)·사진·로고, 판매 페이지·AI 장점 후보, 자료 문서에서 사실 뽑기 (domain·application·adapter·config) |
| [`publishing/`](publishing) | 인스타 연결(로그인·토큰, 앱에서 시작하면 앱으로 돌아가기), 캐러셀 게시, 자동 게시 |
| [`notification/`](notification) | 폰 알림(앱): 기기 등록·해제, 광고 완성·실패·게시 결과를 FCM으로 |
| [`page/`](page) | 블로그 광고글·쇼핑몰 상세페이지: 사실 잠금·규칙 검수(domain), 제작·고치기·내보내기(application), API·작업·DB·AI·크로미움(adapter) |
| [`ad/domain/`](ad/domain) | 엔진·렌더러·API·화면이 함께 쓰는 규격 (브리프·카피 결과·진행 단계·카드 틀) |

시작점은 `BackendApplication.java`. 광고 한 편이 만들어지는 길: `ad/application/request`(브리프) → `ad/adapter/in/job/GenerateJob`(작업) → `ad/application`(기획·카피·검수·사진 고르기) → `ad/application/paint/CardMaker`(그리기, 지금은 늘 분위기별 기본 틀) → `ad/adapter/out/persistence`(저장) → `publishing`(게시).

## 의존 방향

```
화면(web) ──HTTP──▶ account · catalog · ad · publishing · page   (기능)
                              │           │
                              ▼           ▼
                          ad.application ──▶ ad 포트
                              │           │
                              ▼           ▼
                           ad.domain (값·규칙)        platform (공통 인프라)
```

- 업무 모듈은 계층·공개 계약으로 나누며 모듈 순환·얼린 규칙 없이 검사한다. 다른 모듈은 ad의 공개 api·port·domain만 본다.
- `page`는 ad의 공개 api·port·domain과 shared만 쓰고, 다른 모듈은 page를 모른다.
- `platform`은 기능 패키지를 쓰지 않고 `shared`의 공통 값·실패 계약만 본다.
- `ad.domain`은 자바 표준·광고·shared의 값만 쓰는 순수 값·규칙이다.

## 리소스·테스트

- 리소스: [`resources/prompts`](../../../resources/prompts) 지시문(글은 `prompts/page`), [`resources/render`](../../../resources/render) 카드·상세페이지 CSS·글꼴, [`resources/db/migration`](../../../resources/db/migration) DB 마이그레이션
- 테스트 지도: [`src/test/java/app/adcheck/README.md`](../../../../test/java/app/adcheck/README.md)

광고의 순수 값·규칙은 [ad/domain](ad/domain), 조회·저장 포트는 [ad/application/port](ad/application/port)에 있다. 옛 contract·engine/check·engine/port 폴더는 비워 지웠다.

블로그 글·상세페이지가 만들어지는 길: `page/application/PageRequests`(요청) → `page/adapter/in/job/PageJob`(작업) → `page/application/MakePage`(쓰기·사실 잠금·검수·그리기) → `page/adapter/out/persistence`(저장). 설계는 [docs/page-module.md](../../../../../../docs/page-module.md).

내 저장소 흐름(문서 → 확정 대기 사실 → 확정·값 바꾸기 → 고른 사실·필수 고지로 글 만들기 → 받은 글 검수)의 설계와 구현 상태는 [docs/store-flow.md](../../../../../../docs/store-flow.md).
