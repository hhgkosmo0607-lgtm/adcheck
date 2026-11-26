# application/shared — 공통 화면 동작

| 파일 | 역할 |
| --- | --- |
| `use-load.ts` | 화면 진입·의존 값 변경 때 읽기, reload·로딩·오류 상태. 최신 요청만 반영하고 의존 값 변경·화면 해제 시 이전 응답 무시 |
| `api-error.ts` | `ApiError`의 상태 번호·본문. 문장 고치기 422의 problems·warnings를 화면에 전달 |

HTTP와 로그인 기술은 가져오지 않는다. 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.

## 화면 동작

| 파일 | 하는 일 |
| --- | --- |
| `types.ts` | 생성 API 규격의 타입 별칭만 다시 내보내기 |
| `photo-colors.ts` | 브라우저 사진 읽기·추천 색·한 점 색을 읽는 포트 |

`browser.ts`: 마지막 브랜드 기억·파일 공유·페이지 이동·기본 확인창·키 입력 구독 포트. 브라우저 구현은 가져오지 않는다.

`use-load.test.ts`: 늦은 응답·오류, 겹친 요청의 로딩, 의존 값 변경, 재조회, 화면 해제를 DOM 없는 훅 실행기로 검사한다. 실제 React 렌더러를 쓰는 화면 통합 시험은 포함하지 않는다.

`browser.ts`: 복사(`copyText`·`copyRich`)와 내려받기(`saveText`·`saveUrl`)도 이 포트로 한다 (블로그 글·상세페이지 내보내기).
