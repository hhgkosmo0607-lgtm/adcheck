# catalog/application — 업무 흐름

스프링·DB·JSON·HTTP 구현을 모르고 port로 바깥을 부른다. config에서 생성한다. 제품 사진 저장의 장수·순서는 저장소가 짧은 트랜잭션으로 보호한다.

| 파일·폴더 | 역할 |
| --- | --- |
| ManageBrands.java | 목록(브랜드마다 로고 주소 포함)·만들기·고치기, 로고 올리기·삭제, 주제 참고 사진 |
| ManageProducts.java | 제품 목록·만들기·고치기·숨기기·상세 정보 저장과 조회. 기존 입력·응답 record도 보관 |
| ManageProductFacts.java | 제품 특징 후보·추가·수정·삭제 |
| ManageProductPhotos.java | 사진 업로드·종류·가져오기·순서·삭제. PhotoRules로 로고·소유 사진 확인 |
| BrandService.java | 브랜드와 제품별 원래 장점·사진을 Materials·SubjectMaterials로 묶기 |
| CatalogForAds.java | 광고의 CatalogReader·CatalogWriter 구현, 광고 값 변환·선택 값 기억, 광고를 만든 브랜드의 최근 사용 시각(`touchBrand`) |
| CatalogForPages.java | 글 모듈의 공개 조회 `api/ProductSheets` 구현. 광고와 같은 조회(확정 사실·사진 순서·로고 빼기·타깃·가격 표시)를 `ProductSheet`로 바꿔 담고, 장르를 업종(`Genre.stored(...).productLine()`)으로 바꾼다 |
| PhotoImporter.java | 판매 페이지 사진 후보 확인·중복 제거·선택한 사진 저장(종류·피사체 위치는 PhotoKindFinder). 크기 읽기는 ImageInspector 포트에 맡김 |
| PhotoKindFinder.java | 올린 사진의 종류·피사체 위치 정하기: AI(PhotoKindAi)가 붙이고, 실패·이상한 답이면 올리기는 성공시키고 `ProductPhotos.defaultKind`. PHOTO_KIND 사용량을 제품에 기록 |
| PhotoFocusFiller.java | 광고의 `PhotoFocusFinder` 구현. 같은 PhotoAnalysis 실행기를 기다린 뒤 저장된 위치를 읽음. 완료·실패·사용자 지정 사진은 다시 분석하지 않음. 테스트 `PhotoFocusFillerTest` |
| PhotoAnalysis.java | DB의 분석 전 사진 복구·전용 실행기·같은 사진 중복 호출 합치기·동시 1~2장 제한. 사진 스레드에 AiCaller 사용자 문맥을 넣음. 실패는 기본 종류로 완료 |
| FactFinder.java | 판매 페이지·제품 사진으로 AI 장점 후보 찾기, 실패 안내 |
| [port](port) | 바깥 연결 계약 |
| [api](api) | 다른 모듈에 공개하는 조회 |

로고를 바꿀 때 이전 로고를 지우고 광고 옵션은 유지한다. 제품은 숨겨도 지난 광고가 남는다. 제품·주제 사진은 저장·종류 AI 호출 전에 ImageInspector로 크기를 읽고 PhotoRules의 짧은 변 400px 규칙을 검사한다. 크기를 읽지 못하는 WebP는 건너뛰고 로고는 최소 해상도 검사에서 뺀다. 판매 링크 사진도 같은 최소 해상도 상수를 쓴다. 자료 소유권 확인과 API 오류 문구는 유지한다. 사실 번호 접두어·주제 사실은 ad 도메인에서 조립한다. 기존 flow·사용자 분리 테스트로 확인한다.

예시 선택에서 파생된 분리 배치는 브랜드 기본 배치로 덮어쓰지 않는다. 예시·좋은 특징은 광고 브리프에만 저장한다.

## AI 사용량

`FactFinder.java`는 FACTS 성공·실패를 product_id와 함께 기록한다. 판매 페이지·사진이 없어 AI를 부르지 않으면 기록도 없다.

`ReviewFinder.java`는 등록한 판매 페이지를 브라우저로 읽어(`SalesPageReader.readReviews`) 후기 후보를 찾고 domain/ReviewCandidates에 원문 확인·120자 상한·중복 제거·최대 8개 선택을 맡긴다. 페이지 없음·읽기 실패·후기 없음은 빈 목록, AI 성공·실패 사용량은 제품에 기록한다. 사용자가 고르고 광고 사용을 확인하기 전에는 저장하지 않는다. 테스트: `ReviewFinderTest.java`.

`ManageProducts.setSpecs`: 상세 정보를 저장하고 제품 상세를 돌려준다. 검사는 값 객체 `ProductSpecs`에 맡긴다. `CatalogForAds`는 상세 정보를 `AdProduct.specs`로 넘긴다.

`SpecFinder.java`: 본인 제품의 판매 페이지 상세 후보만 조회한다(저장 없음). 구조 추출 결과가 있으면 AI 없이 반환, 없으면 `SpecSuggesterAi`로 찾고 원문 쌍·길이를 검사한다. source는 table(표·정의 목록·콜론 쌍), ai, none. AI 성공·실패 사용량은 제품 ID로 기록한다. FactFinder도 같은 브라우저 보완 글을 읽는다. ReviewFinder는 늘 브라우저로 읽는다. 시험: `SpecFinderTest.java`(표 우선·원문·실패·소유권·저장 없음).
## 사진 순서·자동 종류·피사체 위치

`ManageProductPhotos.upload`는 검사·파일 저장 뒤 기본 종류와 `PENDING` 상태로 저장하고 바로 응답한다. `kind`를 보내거나 `setKind`로 고치면 `USER` 상태다. `PhotoAnalysis`가 종류·초점을 구해 `AI` 상태로 바꾸며, 실패도 기본 종류를 유지하고 끝낸다. 사용자 수정 보호는 `Asset.analyzed`와 저장소의 조건부 갱신이 함께 지킨다. 사진·제품·계정이 지워졌거나 제품이 숨겨졌으면 분석하지 않는다.

`ManageProductPhotos.reorderPhotos`는 사진 전부의 순서를 받는다. 맨 앞이 대표이며 새 사진은 맨 뒤에 붙는다. 동시 업로드의 장수·기본 종류·순서는 `BrandStore.addProductPhoto`가 제품 줄을 잠가 정한다. 실패한 DB 저장의 새 파일은 지운다.

`ManageProducts.PhotoView`에는 선택 `focus`·`analysisStatus`가 있다. `CatalogForAds.finishPhotoAnalysis`는 광고 제작 작업(`GenerateAd`)이 시작할 때만 불려 해당 제품들의 분석 전 사진을 모두 기다린다. 광고 요청·되묻기·특징 찾기처럼 바로 답하는 요청은 기다리지 않는다 (AI가 붐비면 사진 한 장에 30초 넘게 걸려 요청 시간을 넘긴다). `PhotoKindFinder.analyzeWithFallback`은 실패 때 이미 저장된 종류를 유지한다. 판매 링크 가져오기는 `PhotoImporter`의 동기 분석을 유지한다. 테스트: `PhotoAnalysisTest`, `PhotoKindFinderTest`, `PhotoFocusFillerTest`, `flow/PhotoOrderFlowTest`.

`CatalogForAds.java`는 요청한 Look.cardStyle을 Brand.Design.cardStyle에 기억하고 광고용 AdBrand로 옮긴다. AUTO도 기억해 다음 광고에서 다시 자동으로 고른다. `ManageBrands.java`는 브랜드 이름·색·로고 수정 때 기억한 분위기와 광고 옵션을 보존한다.

`ManageProductPartsTest.java`: 특징 저장의 공백 정리·소유 제품 조회, 사진 삭제의 제품 소속·DB 삭제 뒤 원본과 누끼본(`PhotoPaths.cutout`, 없어도 성공) 파일 삭제 순서, 가져오기 전 소유 사진 확인을 검사한다.

`AdMaterialFinder.java`는 광고 생성 때 판매 페이지 글과 업로드 사진을 자동으로 모아 `FactSuggesterAi`를 한 번 호출한다. 여러 제품도 글과 사진을 한 입력으로 모은다. 페이지·사진 읽기는 각각 실패해도 다른 쪽을 사용하며, 둘 다 없거나 AI가 실패하면 빈 목록이다. 결과는 저장·캐시하지 않는다. 성공·실패 사용량은 원래 토큰·비용을 보존해 MATERIALS 단계와 요청 ID로 기록한다. `CatalogForAds.advertisingMaterials`가 이 흐름을 광고 포트에 연결한다. 테스트: `AdMaterialFinderTest.java`.

`DeleteBrand.java`: `BrandDataEraser`의 DB 삭제가 커밋된 뒤 `DeletedFiles`로 로고·주제 사진·숨긴 제품의 사진과 파생 파일·광고 카드 폴더를 정리한다. 인스타 게시물은 남는다.

## 사실 확정·문서 (docs/store-flow.md)

| 파일 | 역할 |
| --- | --- |
| ReviseFacts.java | `confirm`(확정 대기 → 확정. 값이 다른 확정 사실이 있으면 `FactClashException`. 둘 다 확정할 때만 `keepBoth=true`로 비교 생략), `clashes`(제품의 짝 목록), `adopt`(새 사실 확정 + 옛 사실 이전 값, 짝이 아니면 400), `restore`(이전 값 → 확정, 대신했던 사실은 확정 대기). 같은 사용자의 변경은 `UnitOfWork`로 차례로 한다 |
| FactClashException.java | 값이 다른 짝을 담은 409 |
| ManageDocuments.java | 문서 올리기(형식·크기 확인 → 원본 저장 → DB 저장 + `JobKind.DOCUMENT` 등록, DB가 실패하면 원본 삭제)·목록·삭제(문서와 그 문서에서 온 사실, 원본 파일) |
| ReadDocument.java | 문서 한 건 처리: 글 뽑기 → 묶음마다 AI 후보 → 검증 → 확정 대기 저장 → 못 읽은 쪽 수 기록. 첫 묶음의 AI 실패는 던져서 대기열이 다시 시도하고, 뒤 묶음의 실패는 받은 데까지만 쓴다. 사용량은 FACTS 단계·제품 번호로 기록 |

- `ManageProductFacts.addFact`는 선택 출처(`source`)를 받아 저장한다. 판매 페이지 후보인데 주소가 없으면 제품의 판매 링크를 넣고, 문서 출처는 거절한다(400).
- `ManageProducts`의 제품 상세는 사실을 모든 상태로 돌려주고, 목록의 `factCount`는 확정 사실만 센다.
- `BrandService`·`CatalogForAds.facts`는 확정 사실만 넘긴다. `CatalogForAds.retiredFacts`는 이전 값과 대신 쓰는 지금 사실을 page 검수에 넘긴다.
- 문서 사실의 근거 칸에는 "올린 문서에서 확인 (3쪽)"만 적는다. 인용은 출처에 따로 둔다 (근거 글의 숫자가 글 검수의 허용 숫자를 넓히지 않게).

테스트: `ReviseFactsTest`, `flow/StoreFlowTest`.
