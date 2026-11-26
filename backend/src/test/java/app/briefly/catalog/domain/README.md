# 도메인 테스트

SpecCandidatesTest.java: 상세 후보 전부·앞 6줄 추천·긴 줄 표시·같은 항목 한 번·순서표에 없는 항목 유지·30줄 상한을 확인한다.

ReviewCandidatesTest.java: 후기 원문 포함·공백·120자 상한·중복·후보 8개·null 입력을 확인한다.

실행: `cd backend && ./gradlew test --offline`

`AssetTest.java`: 분석 전 상태만 AI 결과를 받고 사용자 변경·완료 사진을 덮지 못하는 규칙.
