# page 테스트 — 블로그 글·상세페이지

| 파일 | 검사 |
| --- | --- |
| `domain/TextReviewTest.java` | 받은 글 검수: 문장 나누기, 자료와 다른 숫자(suggest)·이전 값·최상급·질병·금지 표현·작업 메모, 협찬 글의 광고 표시 문구 |
| `domain/FactLockTest.java` | 사실 잠금 사유 4가지와 통과하는 경우, 제목·구역 제목·코드가 채운 구역, 검수에 걸린 곳 빼기 |
| `domain/PageRulesTest.java` | 규칙별 통과·실패, `suggest` 채우기(답이 하나일 때만), 제목·구역 제목의 -1 순번, AI 의미 검수 지적의 자리 찾기 |
| `domain/PageAssemblyTest.java` | 구역 순서·코드가 채우는 구역·사진 붙이기, 모르는 이름 읽기, 블록 고치기·지우기, 마크다운·HTML 내보내기 |
| `application/MakePageTest.java` | 가짜 포트로 제작 흐름: 잠금으로 빼기, 걸린 블록 한 번 다시 쓰기, 그래도 걸리면 빼기, 의미 검수 CHECK, 상세페이지 그리기, 사용량 기록, 실패 표시 |
| `adapter/out/render/DetailHtmlTest.java` | 상세페이지 HTML 구조·이스케이프·색 변수·자를 자리 (크로미움 불필요) |
| `adapter/out/render/DetailRenderTest.java` | `-Prender`: 실제 크로미움으로 그려 `build/render-out/page-detail-*.jpg`에 남긴다 |

API 전체 흐름은 [`flow/PageFlowTest`](../flow/PageFlowTest.java)에 있다.

실행: `cd backend && ./gradlew test --offline --tests 'app.briefly.page.*' --tests '*PageFlowTest'`

`PageRulesTest`에는 `RETIRED_VALUE`(이전 값만 걸리고 지금 값을 suggest로)·`MISSING_NOTICE`(고지 블록을 지우면 실패, 요청한 고지 블록은 숫자·질병 검사 제외)가, `PageAssemblyTest`에는 고지 붙이는 자리(블로그 마무리 끝·상세 구매 안내 앞)가 더해졌다. 숫자 읽기 테스트는 `shared/domain/number/KoreanNumbersTest`로 옮겼다.
