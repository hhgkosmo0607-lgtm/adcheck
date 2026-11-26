# domain/product — 제품 값 계산

| 파일 | 하는 일 |
| --- | --- |
| `photo-upload.ts` | 긴 변 2000px 크기 계산·15MB 한도·사진 안내 문구 |
| `photo-upload.test.ts` | 가로·세로·작은 사진·2000px·15MB 경계 검사 |
| `specs.ts` | 상세 정보(항목·내용 줄) 서버 응답 읽기·정리·검사·줄 더하기/지우기/고치기. 서버 `ProductSpecs`와 같은 한도(6줄·항목 20자·내용 40자, 글자 수는 코드 포인트) 판매 페이지 후보(`SpecCandidate`: 추천·너무 김)·처음 고를 추천 번호·6줄 넘게 고르기 안내 |
| `specs.test.ts` | 빈 줄 빼기·한도·줄 편집·바뀜 비교 검사 |
| `photo-order.ts` | 사진 순서: 끌어 놓기·← → 옮기기(`movePhoto`, 원래 목록은 그대로), 맨 앞 = 대표(`isCover`, 서버 `ProductPhotos.cover`와 같은 뜻), 순서가 바뀌었는지(`sameOrder`) |
| `photo-order.test.ts` | 앞으로·뒤로 옮기기, 끝에서 그대로, 원본 보존, 맨 앞 대표, 같은 순서 비교 |
| `store-types.ts` | **손으로 적은** 내 저장소 API 타입: 사실의 새 칸(`status`·`source`·`replacedBy`), 값이 다른 짝(`Clash`), 문서(`StoreDocument`). 백엔드 규격이 나오면 생성 타입으로 바꾼다 (docs/store-flow.md 2·3·6장) |
| `facts.ts` | 서버 사실 읽기(`readFact`: 새 칸이 없으면 확정·직접 입력·null), 상태별 묶기(`groupFacts`), 확정만 고르기, 저장소 카드 숫자(`storeCounts`), 출처 라벨·주소·펼칠 내용, 이전 값을 대신한 사실, 짝 목록·409 본문 읽기(`readClashes`·`clashesFromError`), 비교 값에 단위 붙이기 |
| `facts.test.ts` | 기본값 읽기·묶기·출처 라벨·짝 읽기·중복 짝·단위 검사 |
| `documents.ts` | 문서 형식(PDF·DOCX·PPTX·XLSX·TXT·MD)·30MB 검사, 목록 읽기, 읽는 중 판단, 방금 끝난 문서, 상태 라벨·설명(뽑은 사실 수·못 읽은 쪽 수·실패 이유), 삭제 확인 글 |
| `documents.test.ts` | 형식·한도·목록 읽기·진행 판단·설명 글 검사 |

## 규칙·테스트

- React·브라우저·생성 타입을 쓰지 않는다. 화면 부품은 [ui/product/specs-editor.tsx](../../ui/product/specs-editor.tsx)
- `cd web && npm test`
