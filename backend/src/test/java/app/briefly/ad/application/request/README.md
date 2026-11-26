# request — 광고 요청 테스트

`CreateAdTest.java`: 장수·특징·사진·주제 검사에 실패하면 카탈로그와 요청을 쓰지 않는지 확인한다. 성공 요청의 AI 타깃 사본·쓰기 값과 순서·주제의 resolve 전 말투 기억도 검사한다. 외부 연결은 목 객체로 대신한다.

실행: `cd backend && ./gradlew test --offline --tests '*CreateAdTest'`

## AI 사용량

`CreateAdTest.java`는 사용량을 포함한 BRIEF 응답 계약으로 기존 저장 순서·거절 동작을 확인한다.

장수 거절 시험은 소개형을 명시한다. 혼합형은 범위 밖 입력 장수도 버리고 자동 계산하는지 따로 검사하며, 성공 요청의 타깃·저장 값·쓰기 순서는 소개형과 혼합형 모두 검사한다.

`CreateAdTest.java`는 빈 대상이 누구나로 조립되고 제품에 기억된 대상을 덮어쓰지 않는지도 검사한다.

`CreateAdTest.java`는 제품·주제 요청 저장 뒤 `touchBrand` 호출 순서와 잘못된 요청의 카탈로그 쓰기 차단을 확인한다.
