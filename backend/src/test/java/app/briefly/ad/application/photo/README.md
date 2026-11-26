# photo — 카드 사진 테스트

| 파일 | 확인하는 것 |
| --- | --- |
| `PhotoPlannerTest.java` | 사진 고르기·순서·중복·제외·실패와 기본 배정 |
| `CardImagesTest.java` | 제품 위치 전달·예전 사진·지운 사진·중복 읽기 방지 |

기본 명령은 `cd backend && ./gradlew test --offline`이다. 실제 AI와 크로미움을 쓰지 않는다.

`PhotoPlannerTest`는 사진이 많아도 장수를 늘리지 않는 계산과, 룩북의 내용 카드에 같은 사진을 다시 써서 빈 사진 칸을 채우는 규칙을 검사한다.
