# 광고 꾸밈 값 검사 위치

광고 꾸밈 값 검사는 [ad/domain/look](../../ad/domain/look)의 `CreativeChoiceTest.java`·`CreativeEvidenceTest.java`에서 한다.

`ProductSpecsTest.java`: 제품 상세 정보(항목·내용 줄)의 최대 6줄·항목 20자·내용 40자·빈 값 거절, 앞뒤 빈칸 지우기, 불변·JSON 왕복.

`PhotoFocusTest.java`: 위치 박스의 경계·넓이·유한한 값 검사, 중심 좌표와 JSON 왕복.
