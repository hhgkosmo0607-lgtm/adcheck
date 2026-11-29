# look — 이번 광고의 꾸밈·예시·자료

| 파일 | 역할 |
| --- | --- |
| `Look.java` | 광고별 색·말투·옵션·분위기·예시. 빈 옵션만 브랜드 기본값으로 채운다 |
| `CardStyle.java` | 깔끔·고급·강렬·캐주얼·감성의 제목용 글꼴·굵기·색·장식·자동 배치 성향과 선택 규칙. 본문은 Pretendard·굵기 500 |
| `CreativeChoice.java` | 예시 버전·방향·좋은 특징·배치와 방향별 조건 |
| `CreativeEvidence.java` | 비교·후기·혜택 자료와 형식 검사·필수 표시 |

`CreativeChoice.java`: 광고별 예시 버전·방향(PHOTO/FEATURE/LIFESTYLE)·좋은 특징·사진/설명 우선 배치. 사진 필요 조건과 사진 최소 영역을 가진 불변 값이다. `Look.creativeChoice`로 전달하며 브랜드 기본값에서는 이어받지 않는다.

`CreativeEvidence.java`: 비교 기준·기준일·제품별 사실 참조, 실제 후기 원문·출처·광고 사용 확인, 혜택 원화 가격·기간·조건·출처·구매 링크를 보관하고 형식을 검사한다. `Offer.endedBy(today)`가 종료일 다음 날부터 만료로 판단한다. `CreativeChoice.java`는 6개 방향과 선택 자료를 이번 광고에만 보관한다. 기존 4인자 생성자·자료 없는 3개 방향을 유지한다.

`CreativeChoice.Direction`이 방향별 자료 종류·주제 글 허용·사용 장면 조건을 정한다. `CreativeEvidence.Material`은 비교·후기·혜택의 sealed 계약이다. 자료 값이 캡션 필수 표시를 가지며 바깥 생성자는 정확히 하나만 받는다. 저장 JSON의 comparison/review/offer 세 칸은 그대로다. `CreativeEvidenceTest`·`CreativeChoiceTest`로 검사한다.

광고 꾸밈 값은 이 패키지에 둔다. `PhotoUse`·`TextLayout`은 shared 값이다. catalog.application의 `CatalogForAds`는 광고용 브랜드 조립에서 Look을 쓰며 catalog.domain은 이 패키지를 쓰지 않는다.

테스트: `ad/domain/look/CreativeChoiceTest`·`CreativeEvidenceTest`. 예전 Look JSON·왕복·기본값 병합·자료 형식을 검사한다.

## 방향별 흐름과 지시문 v2

`CreativeChoice.java`는 choice-v1·choice-v2를 읽으며 새 선택의 기본은 choice-v2다. `usesCardFlow()`로 새 흐름 적용 여부를 알려 준다. 예전 저장 버전은 읽을 때 바꾸지 않는다.

`CreativeChoice.java`: `REVIEW_QUOTE_MAX`(120자)와 `materialProblem()`으로 choice-v2 후기의 카드 원문 길이를 검사한다. choice-v1과 `CreativeEvidence.Review` 형식 상한(300자)은 유지한다. 웹 `creative-rules.json`과 `CreativeRulesContractTest`로 상한을 대조한다.

`CreativeChoice.java`는 choice-v2 비교 기준 30자·단위/방식 20자 상한을 가진다. 자료 형식의 80/40자와 choice-v1은 유지한다. `CreativeEvidence.Offer.requiredText(boolean)`은 새 흐름에서만 가격에 쉼표를 넣고, 인자 없는 호출은 예전 표시를 유지한다.

`AdExtras.java`는 선택 후기·혜택을 함께 담는 불변 값이다. `Look.extras`로 요청·저장 JSON에 전달하며 브랜드 옵션에서는 이어받지 않는다. 기존 `CreativeEvidence.Review`·`Offer`와 자료 검사 객체를 재사용하고 후기 120자 상한을 지킨다.

`CardStyle.java`는 캐주얼에 브랜드색(없으면 사진색)의 밝은 파스텔 배경과 진한 글자를 쓴다. 감성은 따뜻한 크림·갈색, 고급은 차분한 회색 계열이다. 색 정책과 글자 대비는 `CardStyleTest`로 검사한다.

`Look.cardStyle`은 AUTO 또는 다섯 분위기 이름이다. null은 브랜드 기억값을 이어받고, AUTO는 기억값을 덮어 자동 선택을 요청한다. `withCardStyle`은 다른 옵션을 보존하는 사본이다. `CardStyleTest`로 우선순위와 저장 JSON 호환을 검사한다. `CardStyle.designBrief`는 AI 카드 디자인에 넘길 분위기 설명(이름·제목 글꼴·색·장식)이고 자동은 빈 글이다. 배치 성향은 기본 틀에서만 쓰고 AI에는 넘기지 않는다(디자인 규칙의 "사진 크게"와 부딪혀서). 색·장식 enum이 각자 한국어 이름을 가진다.

`CardStyle.choose`는 장르가 없으면 `Genre.orDefault`의 공통 기본값을 사용한다.
