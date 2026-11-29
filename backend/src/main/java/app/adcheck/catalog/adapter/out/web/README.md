# catalog/adapter/out/web — 판매 페이지

| 파일 | 역할 |
| --- | --- |
| `SalesPage.java` | SalesPageReader 구현. HTTP 가져오기·리다이렉트·읽기 시간/크기 제한과 결과 조립 |
| `SafeAddress.java` | http(s)·기본 포트·공개 주소 검사, 리다이렉트마다 내부 주소 차단 |
| `PageText.java` | 문자 인코딩 판별, HTML·페이지 안 JSON 설명과 문자열 추출 |
| `PageImages.java` | 대표 이미지·상품 사진 주소 추출, 상대 주소 해석·중복/아이콘 제외 |

정규식·제한값·오류 문구·추출 순서는 유지한다. 전체 경로 대신 import를 쓴다. `catalog/adapter/out/web/SalesPageTest`로 주소 검사·글·이미지 추출을 확인한다. 테스트는 공개 웹에 연결하지 않는다.

판매 글 읽기: 처음 HTML이 짧거나(1500자 미만) 상세 쌍이 없으면 공용 `platform/browser/BrowserPage`로 다시 읽는다. 후기 찾기(`readReviews`)는 처음 HTML이 길어도 늘 브라우저로 읽는다. 많은 쇼핑몰이 "Review" 제목만 HTML에 두고 후기 글은 페이지가 뜬 뒤 따로 불러오기 때문이다(`needsBrowser`). 모든 document·script·XHR·fetch 요청은 `SalesPage.fetch`를 거쳐 공개 주소·리다이렉트·크기를 다시 검사한다. 브라우저 실패 시 처음 HTML을 쓴다. `PageBody.java`는 제한된 본문 수신과 취소를 맡는다(본문까지 HTTP 시간 제한). `PageSpecs.java`는 table의 두 칸 행·dt/dd·콜론 쌍을 읽고 `SpecCandidates`로 고른다. 사진 가져오기 경로는 그대로다.

시험: `PageSpecsTest.java`(구조·원문 전부), `PageBodyTest.java`(한도 초과 취소), `SalesPageBrowserTest.java`(render 태그). 고정 파일은 `src/test/resources/sales-page/`의 dynamic.html·table.html·empty.html·review-api.html(+json)이다.
