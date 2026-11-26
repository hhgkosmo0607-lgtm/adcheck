# domain/product — 제품 값 계산

| 파일 | 하는 일 |
| --- | --- |
| `photo-upload.ts` | 긴 변 2000px 크기 계산·15MB 한도·사진 안내 문구 |
| `photo-upload.test.ts` | 가로·세로·작은 사진·2000px·15MB 경계 검사 |
| `specs.ts` | 상세 정보(항목·내용 줄) 서버 응답 읽기·정리·검사·줄 더하기/지우기/고치기. 서버 `ProductSpecs`와 같은 한도(6줄·항목 20자·내용 40자, 글자 수는 코드 포인트) 판매 페이지 후보(`SpecCandidate`: 추천·너무 김)·처음 고를 추천 번호·6줄 넘게 고르기 안내 |
| `specs.test.ts` | 빈 줄 빼기·한도·줄 편집·바뀜 비교 검사 |
| `photo-order.ts` | 사진 순서: 끌어 놓기·← → 옮기기(`movePhoto`, 원래 목록은 그대로), 맨 앞 = 대표(`isCover`, 서버 `ProductPhotos.cover`와 같은 뜻), 순서가 바뀌었는지(`sameOrder`) |
| `photo-order.test.ts` | 앞으로·뒤로 옮기기, 끝에서 그대로, 원본 보존, 맨 앞 대표, 같은 순서 비교 |

## 규칙·테스트

- React·브라우저·생성 타입을 쓰지 않는다. 화면 부품은 [ui/product/specs-editor.tsx](../../ui/product/specs-editor.tsx)
- `cd web && npm test`
