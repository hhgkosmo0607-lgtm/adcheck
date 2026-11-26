# infrastructure/product — 제품·장점·사진 연결

`product-repository.ts`가 application의 `ProductRepository`를 구현한다. API 주소와 요청·응답 처리는 이곳에 둔다.

- 공통 호출은 `../http/api.ts`, 인증은 `../auth/auth.ts`를 쓴다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`. `../http/repositories.test.ts`에서 가짜 응답으로 주요 계약을 확인한다.


`product-repository.ts`의 suggestReviews는 POST /api/products/{id}/review-suggestions를 호출한다. 가짜 응답 계약 시험은 ../http/repositories.test.ts에서 주소·POST·원문과 출처 배열을 확인한다.

`product-repository.ts`의 후기 후보(`suggestReviews`)는 빈 원문·출처가 있는 후보를 걸러 `{quote, sourceUrl}`만 넘긴다(서버 응답 칸은 선택 칸으로 내려옴).

`setSpecs`는 PUT /api/products/{id}/specs에 상세 정보 줄 목록 전체를 보낸다. `../http/repositories.test.ts`가 주소·PUT·본문을 확인한다.

`product-repository.ts`의 suggestSpecs는 POST /api/products/{id}/spec-suggestions를 부른다. 별도 PUT specs로 저장한다.
`reorderPhotos`는 PUT /api/products/{id}/photos/order에 `{photoIds}`를 보낸다. `../http/repositories.test.ts`가 주소·PUT·본문을 확인한다.

`uploadPhoto`는 올린 사진의 응답(`id`·분석 상태)을 돌려준다. 여러 장을 동시에 올린 뒤 이 `id`로 고른 순서를 저장한다(`application/product/upload-photos.ts`).
