# catalog — 브랜드·제품

브랜드·제품·장점·사진·로고를 관리한다. 판매 링크의 글·사진과 AI 장점 후보도 여기서 다룬다. 제품 사진은 기본 종류로 먼저 저장하고 전용 실행기에서 뒤에 분석한다. 응답의 선택 값 `analysisStatus`로 진행 상태를 알린다.

| 폴더 | 하는 일 |
| --- | --- |
| [domain](domain) | Brand·BrandFact·Asset·Product 값, ProductPhotos·PhotoRules 규칙 |
| [application](application) | 관리 흐름, 판매 링크 가져오기, 광고 포트 구현 |
| [adapter](adapter) | 웹·DB·파일·판매 페이지·AI·사진 읽기 |
| [config](config) | CatalogConfig 빈 조립 |

광고는 catalog를 모른다. CatalogForAds가 광고의 CatalogReader·CatalogWriter를 구현하며 재료를 AdContext·AdBrand·AdProduct·AdFact·AdPhoto로 바꾼다. 인스타 연결은 application/api/BrandDirectory로 사용자 소유 브랜드인지 확인한다. 글 모듈(page)은 application/api/ProductSheets로 제품 재료를 읽는다 (CatalogForPages가 광고와 같은 조회를 ProductSheet로 바꿔 담는다).

테스트: `cd backend && ./gradlew test --offline`. API 흐름은 `flow/RequestToPreviewFlowTest`·`SubjectFlowTest`·`platform/common/UserIsolationTest`, 구조는 `architecture/ArchitectureTest`·`ModuleCycleTest`.

## 내 저장소 흐름 (docs/store-flow.md)

- **사실의 상태와 출처**: 사실(`BrandFact`)은 확정·확정 대기·이전 값 중 하나이고 출처(직접 입력·판매 페이지·사진·문서)를 가진다. 광고·블로그·상세가 읽는 재료(`CatalogForAds`·`BrandService`)에는 확정만 들어간다.
- **값 비교·바꾸기·되돌리기**: `domain/FactClashes`가 같은 대상·같은 단위·다른 값인 짝을 찾고, `application/ReviseFacts`가 확정(값이 다르면 409)·새 값으로 바꾸기·되돌리기를 한다.
- **문서에서 사실 뽑기**: 문서를 올리면(`ManageDocuments`) 작업 대기열(`JobKind.DOCUMENT`)에서 `ReadDocument`가 글 뽑기 → AI 후보 → 인용·숫자 검증(`domain/DocumentFacts`) → 확정 대기 저장을 한다.
- **필수 고지**: 브랜드의 `requiredNotices`. 글에 붙이는 일은 page 모듈이 한다.

테스트: `catalog/domain/FactClashesTest`·`BrandFactTest`·`DocumentFactsTest`, `catalog/application/ReviseFactsTest`, `catalog/adapter/out/document/OfficeDocumentReaderTest`, `flow/StoreFlowTest`.
