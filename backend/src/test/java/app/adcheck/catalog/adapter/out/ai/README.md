# 테스트

## AI 사용량

`FactSuggesterTest.java`는 사용량과 후보를 함께 돌려주는 계약에 맞춰 후보 필터와 판매 페이지 최상급 후보의 경고를 확인한다.

`ReviewSuggesterTest.java`: v1/v2 후기 지시문·REVIEWS 단계와 JSON 해석 실패 뒤 사용량 보존을 확인한다.

`SpecSuggesterTest.java`: v1/v2의 SPECS 단계·원문 쌍 응답·JSON 실패 뒤 사용량 보존.
`PhotoKindSuggesterTest.java`: v1/v2 모두 PHOTO_KIND 단계·사진 1장·JSON 아님, 느슨한 한 단어 답 읽기와 애매한 답 거절, 호출 실패를 확인한다.

`PhotoKindSuggesterTest.readsFocusAndKeepsKindWhenFocusIsMissingOrInvalid`: JSON의 정상 위치, 위치 없음, 범위 밖·넓이 0·숫자가 아닌 값·누락·깨진 JSON을 확인한다.
