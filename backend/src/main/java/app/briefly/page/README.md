# page — 블로그 글·상세페이지

제품의 사실 목록으로 **블로그 광고글**과 **쇼핑몰 상세페이지**를 만든다. AI가 쓴 글은 사실 잠금과 규칙 검수를 거치고, 걸린 곳이 남으면 내보낼 수 없다. 설계는 [docs/page-module.md](../../../../../../../docs/page-module.md).

| 계층 | 파일·역할 |
| --- | --- |
| [domain](domain) | 글 값(Page·PageDraft·Section·Block), 숫자 읽기(KoreanNumbers), 사실 잠금(FactLock), 규칙 검수(PageRules), 구역 정리(PageAssembly), 내보내기(PageExport) |
| [application](application) | PageRequests(요청·다시 만들기·삭제), MakePage(제작 흐름), EditPage(블록 고치기), PageQueries(조회·목록·내보내기) |
| [application/port](application/port) | PageStore(저장), PageWriterAi(쓰기·고치기·의미 검수), PagePainter(그리기), PageFiles(이미지 저장) |
| [adapter/in/web](adapter/in/web) | PageController(API), PageViews(응답 모양) |
| [adapter/in/job](adapter/in/job) | PageJob(작업 대기열 처리기) |
| [adapter/out](adapter/out) | DB(persistence)·AI(ai)·크로미움(render)·파일(storage) 구현 |
| [config](config) | PageConfig(유스케이스 조립) |

## 제작 흐름 (`JobKind.PAGE`)

재료 읽기(`CatalogReader.context`) → 쓰기(AI) → 구역 정리 → 사실 잠금 → 규칙 검수 → 걸린 블록만 한 번 다시 쓰기(AI) → 그래도 걸리면 빼기 → AI 의미 검수(CHECK만) → 상세페이지면 그려서 저장 → 완료.

## 규칙

- page는 `ad`의 공개 부분(`ad.application.port.CatalogReader`, `ad.domain.context`, `ad.domain.check.ComplianceRules`)과 `shared`만 쓴다. 다른 모듈은 page를 모른다 (`ArchitectureTest` A4).
- `page.domain`은 자바 표준과 `shared`만 쓴다. 광고의 사실(`AdFact`)은 application에서 `Fact`로 바꿔 넘긴다.
- 언어는 한국어만 만든다. 숫자 읽기·낱말 목록은 `NumberReader`·`Lexicon` 뒤에 있어 `PageLanguage.of(locale)`에서 갈아 끼운다.
- 5장의 API 경로와 JSON 칸 이름은 화면과의 약속이라 바꾸지 않는다.
- AI 이미지 생성은 하지 않는다. 사진은 제품에 올린 사진만 쓴다.

## 테스트

- `page/domain/KoreanNumbersTest`·`FactLockTest`·`PageRulesTest`·`PageAssemblyTest`: 숫자 읽기, 잠금 사유 4가지, 규칙별 통과·실패와 `suggest`, 구역 정리·내보내기
- `page/application/MakePageTest`: 가짜 포트로 제작 흐름 (다시 쓰기 한 번, 빼기, 의미 검수, 그리기)
- `page/adapter/out/render/DetailHtmlTest`(기본)·`DetailRenderTest`(`-Prender`, 실제 크로미움)
- `flow/PageFlowTest`: 가짜 AI·가짜 렌더러로 API 전체 흐름과 사용자 분리
