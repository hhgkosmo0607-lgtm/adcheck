# catalog/config — 조립

`CatalogConfig.java`가 DeleteBrand(BrandDataEraser·DeletedFiles 연결)·BrandService·CatalogForAds·PhotoImporter·FactFinder·ManageBrands·ManageProducts·ManageProductFacts·ManageProductPhotos를 @Bean으로 만든다. 공개 조회 BrandDirectory도 사용자별 BrandStore에 연결한다. PhotoImporter·ManageProductPhotos·ManageBrands에는 ImageInspector 포트(ImageIoInspector 구현)도 주입한다. 어댑터는 스프링이 찾아 연결한다. 기존 API 통합 테스트로 조립과 흐름을 확인한다.

## AI 사용량

`CatalogConfig.java`는 장점 찾기에 공통 AiUsageStore를 주입한다.

`CatalogConfig`는 `ReviewFinder`의 제품·페이지·후기 AI·사용량 포트를 조립한다.

`CatalogConfig`는 상세 후보 조회 `SpecFinder`와 사진 종류 붙이기 `PhotoKindFinder`(PhotoImporter·PhotoAnalysis에 주입), 사진 전용 `PhotoAnalysis`, 광고의 위치 조회 `PhotoFocusFiller`도 조립한다.

`CatalogConfig.java`는 `AdMaterialFinder`에 사진·판매 페이지·후보 AI·사용량 포트를 주입하고 `CatalogForAds`에 연결한다.

`adcheck.photo-analysis.concurrency`는 동시 분석 수(1~2, 기본 2)다. `PhotoAnalysis`는 종료 시 실행기를 닫는다. `CatalogForAds`와 `PhotoFocusFiller`도 같은 실행기를 공유한다.
