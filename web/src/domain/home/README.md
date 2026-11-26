# domain/home — 소개 화면 자료

| 파일 | 하는 일 |
| --- | --- |
| `next-step.ts` | 홈의 다음 할 일(`nextStep`: 제품 없음 → 저장소에 제품 추가 / 확정 대기 있음 → 확인하기 / 확정 사실 없음 → 사실 넣기 / 준비됨 → 만들기. 제목·설명·단추·주소를 함께 준다), 안내 단계 상태, 최근 것부터 자르기(`recentFirst`). `next-step.test.ts`가 검사 |
| `showcase.ts` | `SHOWCASE_ROWS`: 홈 화면 광고 띠의 가상 브랜드 이미지 목록. 장르를 섞은 3개 줄이며 `ui/home`에서 표시 |

## 규칙·확인

- React·브라우저 API 없이 이미지 경로만 둔다. 기존 목록·순서를 유지한다.
- `cd web && npx tsc --noEmit && npm run lint`로 부르는 화면과 의존 방향을 확인한다.

`showcase.ts`는 홈 전용 쇼케이스 15장(생활용품 3·패션 5·화장품 4·앱 3)과 장르 예시를 섞는다. `ExamplesRefreshTest`는 이 목록에 있는 파일 이름을 그대로 써서 현재 렌더러로 그림을 만든다.
