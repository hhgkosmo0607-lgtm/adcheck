# infrastructure/page — 블로그 글·상세페이지 API 연결

`page-repository.ts`가 application의 `PageRepository`를 구현한다 (`/api/products/{productId}/pages`, `/api/pages/{id}`, `…/blocks`, `…/retry`, `…/export?format=`, 구성 선택지 `/api/pages/categories`).

- page API는 아직 생성 규격(`api/schema.d.ts`)에 없어서 공통 클라이언트(`../http/api.ts`)를 경로 글자로 부른다. 백엔드 규격이 나오면 `npm run gen:api` 뒤 느슨한 타입을 지운다.
- `page-repository.test.ts`: 가짜 응답으로 경로·메서드·본문, 204, 내보내기 409를 확인한다.
