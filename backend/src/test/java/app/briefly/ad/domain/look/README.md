# look — 광고 꾸밈·자료 검사

- `CardStyleTest.java`: 요청·말투·목적·장르별 자동 선택, 직접 선택 우선, 브랜드 병합·자동 초기화와 예전 JSON 호환. 캐주얼의 브랜드색·사진색 파스텔 변환, 감성의 따뜻한 색과 고급의 중립색 구분, 글자 대비 4.5:1을 검사한다.
- `CreativeChoiceTest.java`: 예시 버전·사진 조건·배치·예전 Look JSON·왕복·기본값 병합.
- `CreativeRulesContractTest.java`: `briefly.repoRoot` 아래 웹 JSON의 방향 목록·사용 장면·주제 글·자료 종류와 모든 배치/특징의 사진 비율을 자바 도메인과 대조.
- `CreativeEvidenceTest.java`: 비교·후기·혜택 입력 경계·자료 하나 제한·필수 표시·JSON 왕복.

`cd backend && ./gradlew test --offline`로 검사한다.

`CreativeChoiceTest.java`: choice-v2 후기 120자 허용·121/300자 거절과 choice-v1 300자 허용을 검사한다. `CreativeRulesContractTest.java`는 웹 후기 상한도 자바 상수와 대조한다.

`CreativeChoiceTest.java`는 비교 30/20자 허용·31/21자 거절, choice-v1 80/40자 유지와 저장 전 쉬운 오류를 검사한다. `CreativeRulesContractTest.java`는 두 비교 상한도 웹 JSON과 맞춘다.
