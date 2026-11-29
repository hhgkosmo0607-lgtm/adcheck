# catalog/adapter/out/persistence — 사용자별 저장소

`BrandRepository.java`는 BrandStore(브랜드·사진), `ProductRepository.java`는 ProductStore(제품·장점)를 구현한다. `PhotoAnalysisRepository.java`는 PhotoAnalysisStore를 구현한다. 전체 대기 사진의 사용자·사진 식별자만 JdbcClient로 읽고, 사진 조회·쓰기에는 UserScopedJdbc를 쓴다. 사용자 분리·제품 API 흐름 테스트로 확인한다.

`ProductRepository`: `products.specs` jsonb에 상세 정보 줄 목록을 쓰고(`setSpecs`) 읽어 `Product.specs`로 만든다. JSON 읽기·쓰기는 `platform.common.Json`.

`BrandRepository`: 브랜드 목록은 `brands.last_used_at`(광고를 만들 때 `touch`로 갱신) 최근순, 안 쓴 브랜드는 만든 순서로 뒤. 광고 모듈의 표는 읽지 않는다. 제품 사진은 `assets.sort_order, created_at` 순서로 읽는다. `addAsset`은 그 제품의 가장 큰 순서 + 1(맨 뒤)로 넣고, `reorderPhotos`는 받은 순서대로 0, 1, 2 …를 쓴다.

`BrandRepository`는 `assets.focus` jsonb와 `PhotoFocus`를 함께 읽고 쓴다. 위치가 없는 사진·로고는 SQL null이다. 단건·제품 사진 목록 모두 같은 변환을 쓴다. `setAssetFocus`는 focus가 null인 사진에만 위치를 쓴다. 시험: `flow/PhotoOrderFlowTest.focusSurvivesUploadImportStorageAndAdConversion`.

`BrandRepository.addProductPhoto`는 제품 줄을 잠가 15장 한도·기본 종류·맨 뒤 순서를 함께 정하고 `PENDING` 또는 `USER` 상태를 저장한다. 기존 `addAsset`은 로고·판매 링크 등 다른 흐름에 쓰며 `AI` 상태다. `setAssetKind`는 사용자 상태를 함께 저장한다. `PhotoAnalysisRepository.complete`는 아직 `PENDING`이고 제품이 숨겨지지 않은 사진만 갱신해, 분석 중 사용자 수정·삭제를 보호한다.

`JdbcBrandDataEraser.java`: 사용자 소유 브랜드와 숨긴 제품까지 잠그고 `RequestDataEraser`로 브랜드 아래 요청을 지운다. 하나라도 진행 중이면 전체 DB 삭제를 되돌린다. 인스타 연결 이력을 지운 뒤 브랜드를 연쇄 삭제하고, 브랜드·제품·결과물의 폴더 목록을 반환한다. 테스트: `BrandAdDeleteTest`.

`ProductRepository`: 사실의 상태·출처·인용·문서 연결·대신한 사실(`brand_facts`의 V32 칸)을 읽고 쓴다. 번호는 상태와 상관없이 제품 안에서 가장 큰 번호 + 1이다. `DocumentRepository.java`: `product_documents`를 사용자 조건으로 읽고 쓰며, 사실 수는 `brand_facts.document_id`로 센다. 문서를 지우면 DB의 on delete cascade로 그 문서의 사실도 지워진다. `BrandRepository`: `brands.required_notices`를 읽고, 수정에서 null이면 저장된 값을 그대로 둔다.
