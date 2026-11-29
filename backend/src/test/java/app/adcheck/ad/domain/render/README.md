# render — 배치 값 검사

크로미움 없이 사진 배치·자르기·색·시드 계산을 확인한다.

| 파일 | 확인하는 것 |
| --- | --- |
| `PhotoPlacementTest.java` | 역할·사진 모양·옵션별 배치, 제품 가림·사진 칸 범위, 룩북형 배치, 혼합형 장점만 사진 모양 한도 적용, 모든 분위기·글 배치·사진 배치의 상자 허용 정책 표 검사 |
| `PhotoShapeTest.java` | 제품 위치·여백·자르는 위치와 잘림·사진 전체 보이기 |
| `RenderValuesTest.java` | 색·시드별 글 모양·배치의 고정값 |

실행: 백엔드에서 `./gradlew test --offline --tests '*PhotoPlacementTest' --tests '*PhotoShapeTest' --tests '*RenderValuesTest'`.
실제 카드 크기와 글 넘침은 `ad/adapter/out/render`의 `-Prender` 시험으로 확인한다.
