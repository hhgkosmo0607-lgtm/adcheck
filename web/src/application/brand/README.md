# application/brand — 브랜드·로고·인스타 연결 포트

`ports.ts`에 화면이 쓰는 `BrandRepository` 인터페이스를 둔다. 목록(`list`)은 브랜드 칸에 로고 주소를 더한 `BrandListItem`을 최근 광고를 만든 순서로 받는다. `remove({id})`로 브랜드와 하위 데이터를 삭제한다. API 주소·HTTP 메서드·구현은 모른다.

- 생성 API 규격은 `import type`으로만 사용한다 (CA-6 예외).
- 화면은 `useRepositories().brand`로 사용한다. 구현은 `app/providers.tsx`에서 넣는다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.

`ports.ts`의 `ShopInput`: 브랜드 저장 본문. 생성 규격의 `BrandInput`에 아직 규격에 없는 `requiredNotices`(필수 고지)를 더한 것 (docs/store-flow.md 6장).
