# catalog — 브랜드·제품

브랜드·제품·장점·사진·로고를 관리한다. 판매 링크의 글·사진과 AI 장점 후보도 여기서 다룬다. 제품 사진은 기본 종류로 먼저 저장하고 전용 실행기에서 뒤에 분석한다. 응답의 선택 값 `analysisStatus`로 진행 상태를 알린다.

| 폴더 | 하는 일 |
| --- | --- |
| [domain](domain) | Brand·BrandFact·Asset·Product 값, ProductPhotos·PhotoRules 규칙 |
| [application](application) | 관리 흐름, 판매 링크 가져오기, 광고 포트 구현 |
| [adapter](adapter) | 웹·DB·파일·판매 페이지·AI·사진 읽기 |
| [config](config) | CatalogConfig 빈 조립 |

광고는 catalog를 모른다. CatalogForAds가 광고의 CatalogReader·CatalogWriter를 구현하며 재료를 AdContext·AdBrand·AdProduct·AdFact·AdPhoto로 바꾼다. 인스타 연결은 application/api/BrandDirectory로 사용자 소유 브랜드인지 확인한다.

테스트: `cd backend && ./gradlew test --offline`. API 흐름은 `flow/RequestToPreviewFlowTest`·`SubjectFlowTest`·`platform/common/UserIsolationTest`, 구조는 `architecture/ArchitectureTest`·`ModuleCycleTest`.
