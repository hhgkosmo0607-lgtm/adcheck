# page 테스트 — 블로그 글·상세페이지

| 파일 | 검사 |
| --- | --- |
| `domain/KoreanNumbersTest.java` | 숫자 읽기: 가격(2백만 원·3만 5천 원·1억 2천만 원)·할인율·용량(1,200ml = 1.2L)·무게·길이·수량·시간, 작은 개수·날짜·"20대"·"원단"은 건너뜀 |
| `domain/FactLockTest.java` | 사실 잠금 사유 4가지와 통과하는 경우, 제목·구역 제목·코드가 채운 구역, 검수에 걸린 곳 빼기 |
| `domain/PageRulesTest.java` | 규칙별 통과·실패, `suggest` 채우기(답이 하나일 때만), 제목·구역 제목의 -1 순번, AI 의미 검수 지적의 자리 찾기 |
| `domain/PageAssemblyTest.java` | 구역 순서·코드가 채우는 구역·사진 붙이기, 모르는 이름 읽기, 블록 고치기·지우기, 마크다운·HTML 내보내기 |
| `application/MakePageTest.java` | 가짜 포트로 제작 흐름: 잠금으로 빼기, 걸린 블록 한 번 다시 쓰기, 그래도 걸리면 빼기, 의미 검수 CHECK, 상세페이지 그리기, 사용량 기록, 실패 표시 |
| `adapter/out/render/DetailHtmlTest.java` | 상세페이지 HTML 구조·이스케이프·색 변수·자를 자리 (크로미움 불필요) |
| `adapter/out/render/DetailRenderTest.java` | `-Prender`: 실제 크로미움으로 그려 `build/render-out/page-detail-*.jpg`에 남긴다 |

API 전체 흐름은 [`flow/PageFlowTest`](../flow/PageFlowTest.java)에 있다.

실행: `cd backend && ./gradlew test --offline --tests 'app.briefly.page.*' --tests '*PageFlowTest'`
