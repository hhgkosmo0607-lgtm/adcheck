# account 테스트

`domain/PkceTest.java`는 S256 기준값·일회용 값·비밀값 문자열 노출 방지를 검사한다. `application/AiConnectionFlowTest.java`는 가짜 HTTP 교환, 암호화·끝 네 자리, WEB·APP 복귀, 취소·만료·재사용·다른 사용자/제공자 state 거절, 사용자별 조회·해제·재연결·계정 삭제 CASCADE를 검사한다.

`cd backend && ./gradlew test --offline`. 실제 OpenRouter와 AI는 부르지 않는다.
