# platform/security 테스트

`AiCallerFilterTest.java`는 인증된 HTTP 요청의 AI 호출자가 맞는지, 오류 뒤 문맥이 남지 않는지, 익명 콜백에는 사용자가 없는지 검사한다. `cd backend && ./gradlew test --offline`.
