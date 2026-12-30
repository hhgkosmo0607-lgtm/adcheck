# catalog/adapter/in/web — 브랜드·제품 API

| 파일 | 역할 |
| --- | --- |
| BrandController.java | 브랜드·로고·주제 사진 HTTP 요청·응답. 브랜드 삭제(`DELETE /api/brands/{id}`)는 성공 204·남의 것 404·진행 중 409. 목록은 `BrandListItem`(브랜드 칸 그대로 + `logoUrl`) |
| ProductController.java | 제품·장점·사진·판매 링크 가져오기·AI 후보 HTTP 요청·응답 |
| Uploads.java | MultipartFile을 파일 포트 입력으로 바꾸기. 업무 확인 뒤 바이트를 읽는다. 크기는 스프링 multipart 설정 한 곳에서 제한한다 |

컨트롤러·메서드·요청/응답 record 이름을 유지한다. 업무 흐름은 ManageBrands·ManageProducts·DeleteBrand로 위임한다. 기존 API 흐름·오류 계약 테스트와 `node Run/local/run.mjs api-check`로 확인한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

`ProductController`의 `POST /api/products/{id}/review-suggestions`는 본인 제품의 등록 판매 주소에서 찾은 `[{quote, sourceUrl}]`을 돌려준다. 빈 목록이면 후기를 찾지 못했다는 뜻이다.

`PUT /api/products/{id}/specs`: 상세 정보 줄 목록 `{lines:[{label, value}]}`을 통째로 바꾸고 제품 상세(`ProductDetail`)를 돌려준다. 빈 목록이면 지운다. 줄 수·길이·빈 값은 `ProductSpecs`가 검사해 400, 남의 제품은 404. 조회 응답의 `product.specs.lines`로 읽는다.

`POST /api/products/{id}/spec-suggestions`: `{lines:[{label,value,recommended,tooLong}],source}`. 후보는 전부(추천 6줄이 앞). 본인 제품만 조회하고 저장하지 않는다. 못 찾으면 빈 lines와 none. 시험: `SpecSuggestionsApiTest.java`(후보·저장 없음·남의 제품 404·로그인 없음 401, 외부 페이지는 가짜).
`PUT /api/products/{id}/photos/order`: 본문 `{photoIds:[…]}`(그 제품의 사진 전부, 원하는 순서)로 사진 순서를 저장하고 제품 상세(`ProductDetail`, `photos`가 새 순서)를 돌려준다. 맨 앞 사진이 대표(표지). 빠짐·중복·빈 목록은 400, 남의 사진·남의 제품은 404. `POST /api/products/{id}/photos`의 `kind`는 보내지 않는다(AI가 붙임). `PATCH /api/products/{id}/photos/{photoId}`(종류 바꾸기)는 예전 앱 호환으로 남긴다.

`ProductController.PhotoView`는 선택 `focus: {x, y, w, h}`를 돌려준다(사진 왼쪽 위 기준 0~1 비율). 제품 상세 `photos[]`와 사진 올리기·종류 변경 응답에 포함되며 위치를 모르면 null이다.

`ProductController`는 제품 조회·저장을 ManageProducts, 특징을 ManageProductFacts, 사진을 ManageProductPhotos에 연결한다. 사진 순서 저장 뒤에는 ManageProducts.get으로 같은 제품 상세 응답을 돌려준다. 경로·응답 필드는 유지한다.

## 사실 확정·문서 API (docs/store-flow.md 6장)

| 파일 | 역할 |
| --- | --- |
| FactController.java | `POST /api/facts/{factId}/confirm`(200 사실, 일반 확정 시 값이 다르면 409 + `clashes`, 둘 다 확정은 `?keepBoth=true`), `GET /api/products/{id}/fact-clashes`, `POST /api/facts/{factId}/adopt`(`{replaces}` → `{adopted, retired}`), `POST /api/facts/{factId}/restore`. 409는 다른 오류처럼 ProblemDetail이고 `clashes` 칸이 더해진다 |
| DocumentController.java | `POST /api/products/{id}/documents`(multipart `file`, 202 `{id}`), `GET /api/products/{id}/documents`(최신순), `DELETE /api/documents/{id}`(204) |

- 사실 응답(`BrandFact`)에 `status`·`source{kind,name,locator,quote}`·`replacedBy`가 더해졌다. 제품 조회의 `facts`에는 모든 상태가 나온다.
- `POST /api/products/{id}/facts`는 선택 칸 `source{kind,name,locator,quote}`를 받는다 (응답의 source와 같은 모양, kind는 MANUAL·PAGE·PHOTO).
- 브랜드 입력·응답·목록에 `requiredNotices`가 더해졌다. 수정에서 보내지 않으면 그대로, 빈 목록이면 지운다.
- 올리기 크기: 스프링 multipart 한도는 문서에 맞춘 30MB다. 사진은 `Uploads.read`가 15MB에서 막고(413), 문서는 `DocumentController`가 30MB에서 막는다(413). 받지 않는 형식·빈 파일은 400.
- 남의 제품·사실·문서는 모두 404다 (`flow/StoreFlowTest.otherUsersGet404OnEveryNewApi`).
