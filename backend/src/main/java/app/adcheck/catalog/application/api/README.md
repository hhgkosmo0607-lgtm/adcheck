# catalog/application/api — 공개 조회

`BrandDirectory.java`: 다른 모듈이 사용자 소유 브랜드인지 확인하는 계약. CatalogConfig가 BrandStore로 연결하며 인스타 연결 시작에서 사용한다. catalog 내부 저장소를 공개하지 않는다. 인스타 연결·사용자 분리 흐름 테스트로 확인한다.

`ProductSheets.java`·`ProductSheet.java`: 글 모듈(page)이 제품 재료(브랜드 이름·말투·금지 표현·대표 색, 제품 이름·가격·타깃·상세 정보·업종, 확정 사실, 사진)와 이전 값을 읽는 계약. `CatalogForPages`가 구현하고 CatalogConfig가 연결한다. page가 인스타 광고(ad)의 포트·값을 모르게 하려고 둔다. 시험: `page/application/MakePageTest`·`PageQueriesTest`, `flow/PageFlowTest`·`StoreFlowTest`.
