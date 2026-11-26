# domain/page — 블로그 글·상세페이지 값 계산

설계: [docs/page-module.md](../../../../docs/page-module.md) 5·6장.

| 파일 | 하는 일 |
| --- | --- |
| `types.ts` | **손으로 적은** page API 타입 (`PageView`·`PageSummary`·`BlockPatch` 등). 백엔드 규격이 나오면 생성 타입으로 바꾼다 |
| `page.ts` | 종류(BLOG·DETAIL)별 라벨·화면 모양·내보내기 선택지, 진행 중 판단·단계 글, 규칙 이름 → 쉬운 말, 심각도, 검수 요약, found→suggest 치환과 PATCH 본문, 글 복사용 텍스트, 파일 이름 |
| `page.test.ts` | 위 계산의 경계 검사 |

- 종류·상태·규칙 값의 비교는 이 폴더에서만 한다. 화면은 함수 결과만 쓴다.
- React·브라우저·생성 타입을 쓰지 않는다. `cd web && npm test`
