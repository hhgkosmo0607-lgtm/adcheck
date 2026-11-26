# 지시문 분리 전 기준 파일

`PromptAssemblerTest`가 한 제품·여러 제품·주제·화장품의 모든 단계 호출을 비교하는 자원이다. 기존 `PromptAssembler` 코드를 직접 컴파일해 만든 결과를 저장했다. 지시문 규칙을 고칠 때 기준 파일도 같은 내용으로 맞춘다. 테스트에는 파일 쓰기 기능이 없다.

| 파일 | 입력 |
| --- | --- |
| `single.json` | Samples의 한 제품·브랜드·사실·기본 말투 |
| `products.json` | 두 제품·서로 다른 사실 접두어·지정 타깃과 말투·광고 꾸밈 |
| `topic.json` | 주제 자료와 관련 제품 두 개·일반 지식 카드 |
| `beauty.json` | 화장품 장르·일반 브랜드 분류·비어 있는 사실과 브랜드 기본값 |

각 파일은 brief·plan·copy(피드백 있음/없음)·rewrite·fix·shorten·review·design의 LlmCall 전체와 photoSystem 문자열, 공개 templateSpec 결과를 담는다. null·빈 목록·다시 쓰기 기본 요청·디자인 수정과 이미지 순서도 확인한다. JSON 표기의 들여쓰기는 비교하지 않고 문자열 안의 공백·줄바꿈은 그대로 비교한다.

실행: `cd backend && ./gradlew test --offline --tests '*PromptAssemblerTest'`

혼합형 추가로 요청 추출에서 MIXED를 고를 수 있다. 기준 JSON의 brief.system만 이 변경에 맞춰 갱신했고 다른 단계는 유지했다.

검수 시스템 지시문은 일반 광고 감상·스타일링 표현과 사실 번호 누락을 허용하고, 근거 없는 수치·효능·구체적 사실 불일치와 화장품 기준을 유지한다.

카피·카드 다시 쓰기·부분 수정의 캡션 지시는 구체적인 첫 줄·짧은 본문·조건부 목록·구매 안내, 반복·공유 마무리 금지와 나쁜 예·좋은 예를 포함한다.
