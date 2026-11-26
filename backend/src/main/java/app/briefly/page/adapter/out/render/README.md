# render — 상세페이지 이미지

상세페이지를 HTML로 만들고 Playwright 크로미움으로 폭 860px JPEG 여러 장을 찍는다.

| 파일 | 역할 |
| --- | --- |
| `DetailRenderer.java` | `PagePainter` 구현. 페이지·글꼴·사진을 우리 주소(`page.briefly.local`)로만 답하고, 구역 아래 끝을 재서 자른 뒤 장마다 찍는다 |
| `DetailHtml.java` | 머리(대표 사진·브랜드·제목·대표 글) + 구역마다 `section` 하나. 글은 모두 이스케이프. 색 변수는 대표색에서 만든다 |
| `DetailSlices.java` | 구역 경계에서만 잘라 한 장이 1,600px을 넘지 않게 묶는다. 구역 하나가 더 길면 그 구역만으로 한 장 |

- 디자인은 [`resources/render/page/detail.css`](../../../../../../../resources/render/page), 글꼴은 `render/fonts/PretendardVariable.woff2`.
- 사진은 폭을 꽉 채우고 비율대로 둔다 (1,150px보다 길면 가운데를 남기고 자름). 사진이 없는 구역은 글만 그린다.
- 글 칸 높이를 정하지 않아 글이 길어도 넘치지 않는다. 띄어쓰기 없는 긴 글도 줄바꿈한다 (`overflow-wrap: anywhere`).
- 대표색이 없거나 잘못된 값이면 중립색. 대표색이 밝으면 그 위 글자는 검정, 흰 바탕 위 강조 글자는 진한 회색으로 바꾼다.
- 광고 카드 렌더러(`ad/adapter/out/render/Chromium`)와 브라우저를 같이 쓰지 않는다. 그릴 때마다 크로미움을 띄웠다 닫고, 한 번에 한 편만 그린다(`synchronized`).

## 테스트

- `DetailHtmlTest`: HTML 구조·이스케이프·색 변수·자를 자리 (크로미움 불필요)
- `DetailRenderTest` (`./gradlew test -Prender --tests '*DetailRenderTest'`): 실제 사진 3장과 긴 글·표로 그려 `build/render-out/page-detail-*.jpg`에 남긴다. 폭 860px, 가로 넘침 0곳을 확인하고 나머지는 눈으로 본다
