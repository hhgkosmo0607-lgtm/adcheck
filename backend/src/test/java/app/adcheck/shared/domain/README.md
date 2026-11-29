# 광고 꾸밈 값 검사 위치

광고 꾸밈 값 검사는 [ad/domain/look](../../ad/domain/look)의 `CreativeChoiceTest.java`·`CreativeEvidenceTest.java`에서 한다.

`ProductSpecsTest.java`: 제품 상세 정보(항목·내용 줄)의 최대 6줄·항목 20자·내용 40자·빈 값 거절, 앞뒤 빈칸 지우기, 불변·JSON 왕복.

`PhotoFocusTest.java`: 위치 박스의 경계·넓이·유한한 값 검사, 중심 좌표와 JSON 왕복.

`number/KoreanNumbersTest.java`: 숫자 읽기 — 가격(2백만 원·3만 5천 원·1억 2천만 원)·할인율·용량(1,200ml = 1.2L)·무게·길이·수량·시간, 작은 개수·날짜·"20대"·"원단"은 건너뜀. (page.domain에서 옮김)
