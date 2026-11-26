# application/product — 제품·장점·사진 포트

`ports.ts`에 화면이 쓰는 `ProductRepository` 인터페이스를 둔다. API 주소·HTTP 메서드·구현은 모른다.

- 생성 API 규격은 `import type`으로만 사용한다 (CA-6 예외).
- 화면은 `useRepositories().product`로 사용한다. 구현은 `app/providers.tsx`에서 넣는다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.


`ports.ts`의 suggestReviews는 제품 하나의 판매 페이지 후기 후보(quote·sourceUrl 배열)를 가져온다. 후보 선택·광고 사용 확인은 화면에서 따로 한다.

`ports.ts`의 `suggestReviews`: 판매 페이지 후기 후보 `{quote, sourceUrl}` 목록. 빈 칸이 있는 후보는 저장소에서 거른다.

`ports.ts`의 `setSpecs`: 상세 정보 줄 목록을 통째로 바꾼다 (빈 목록이면 지움).

`ProductRepository.suggestSpecs`: 상세 후보 조회(저장 없음), SpecSuggestions 응답(줄마다 추천·너무 김 표시).
`ports.ts`의 `reorderPhotos`: 그 제품의 사진 전부를 원하는 순서로 저장하고 제품 상세를 받는다. 맨 앞 사진이 대표다. 사진 종류는 서버 AI가 붙이며 화면에서 바꾸지 않는다.

`upload-photos.ts`: 사진을 세 장씩 동시에 올리고, 다 올린 뒤 고른 순서대로 맨 뒤에 붙도록 순서를 저장한다. 일부가 실패해도 나머지를 기다린 뒤 첫 오류를 알린다. `upload-photos.test.ts`: 동시 개수·순서 저장·일부 실패 시험.

`photo-analysis.ts`: 분석 전(`PENDING`) 사진이 있을 때만 3초마다 제품을 다시 읽어 "분석 중" 표시를 갱신한다. 돌려준 함수를 부르면 멈춘다. `photo-analysis.test.ts`: 분석 전일 때만 갱신·멈춤 시험.
