# 판매 페이지 고정 파일

`dynamic.html`: 처음에는 후기 없음, JavaScript로 늦게 후기 추가. `table.html`: 상품 정보 고시 table. `empty.html`: 후기·상세 정보 없음. `review-api.html`: 처음 HTML에 "Review" 제목·상품 표·긴 설명이 있지만 후기 글은 광고 요청 80개 뒤 `/api/reviews/…`로 따로 온다(응답은 `review-api.json`). 실제 쇼핑몰(아크테릭스) 구조를 줄인 것. 외부 자원 없이 SalesPageBrowserTest가 가짜 공개 주소에 응답 바이트로 공급한다.
