# page — 상세페이지 디자인

`detail.css`: 쇼핑몰 상세페이지 (폭 860px, 세로로 긴 한 장). HTML은 `page/adapter/out/render/DetailHtml`, 찍기는 `DetailRenderer`.

- 구역 클래스: `head`(대표 사진·브랜드·큰 제목), `feature`(사진 꽉 + POINT 번호 + 제목 + 글), `specs`(표), `howto`(번호 목록), `purchase`(대표색 바탕). 구역은 흰색과 옅은 회색(`tint`)을 번갈아 쓴다
- 블록 클래스: `text`(문단), `bullets`(목록), `table`(표), `notice`(안내 상자)
- 색 변수는 `DetailHtml.colors`가 넣는다: `--accent`, `--accent-text`, `--on-accent`, `--on-accent-line`
- 칸 높이를 정하지 않는다. 글이 길면 아래로 늘어나고, 렌더러가 구역 경계에서 잘라 여러 장으로 만든다
- 글꼴은 `../fonts/PretendardVariable.woff2` (`{{fontUrl}}` 자리에 렌더러가 주소를 넣는다)
