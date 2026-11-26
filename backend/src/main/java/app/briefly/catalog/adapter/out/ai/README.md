# catalog/adapter/out/ai — AI 장점 후보

`FactPrompts.java`는 설정한 버전의 prompts/{version}/facts.md를 읽고 제품·기존 장점·페이지 글·사진 수를 조립한다. `FactSuggester.java`는 FactSuggesterAi 구현으로 platform/ai를 부르고 JSON을 해석한다. 페이지 인용 확인, 의료 표현·근거 없는 효능·기존 장점·중복 제외, 후보 8개 한도를 유지한다. 판매 페이지 인용으로만 남은 최상급·효능 후보에는 근거 확인 경고(`Suggestion.warning`)를 단다. 위험 표현은 ad.domain.check.ComplianceRules를 쓴다 ("100%" 같은 표기도 최상급으로 보아 경고가 붙는다).

테스트: `catalog/adapter/out/ai/FactSuggesterTest`. 실제 AI는 부르지 않는다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

## AI 사용량

`FactSuggester.java`는 JSON 해석 전에 응답 사용량을 모아 실패에도 보존한다.

## 방향별 흐름과 지시문 v2

`FactPrompts.java`도 `briefly.prompts.version`(기본 v2)을 받아 같은 버전의 facts.md를 읽는다. v1·v2만 허용한다.

`ReviewSuggester.java`는 REVIEWS 호출·응답 해석을 맡는다. `FactPrompts.reviews`는 v1/v2의 reviews.md를 읽는다. 원문 포함 검사는 `ReviewFinder`에서 한 번 한다.

`SpecSuggester.java`: SPECS 단계 호출·JSON lines 해석. `FactPrompts.specs`는 v1/v2의 specs.md를 읽는다. 실패 사용량 보존 시험은 `SpecSuggesterTest.java`.
## 사진 종류·피사체 위치

`PhotoKindSuggester.java`는 PhotoKindAi 구현이다. 사진 한 장을 줄여(`ImageShrink`) PHOTO_KIND 단계로 한 번 보내고 JSON의 kind(PRODUCT·DETAIL·SCENE)와 focus(x·y·w·h)를 읽는다. 위치가 없거나 숫자·범위·넓이가 잘못되면 종류만 쓴다. 예전 한 단어 답도 읽으며 종류를 알아듣지 못하면 유스케이스가 기본 규칙으로 붙인다. `FactPrompts.photoKind`는 버전과 상관없이 `prompts/v2/photo-kind.md`를 쓰고 JSON 응답을 요청한다. 테스트: `PhotoKindSuggesterTest`.

`DocumentFactExtractor.java`: 문서의 쪽 묶음에서 사실 후보를 받는다 (`Stage.FACTS`, 지시문 `prompts/document/facts.md`, 답의 모양은 JSON 스키마로 넘긴다). 쪽은 `{locator, text}` JSON으로 싣고, 사용자 글 첫 줄 `# 문서 작업: FACTS`로 호출을 알린다 (가짜 AI `support/DemoDocumentAi`가 이 줄을 본다). 후보를 믿을지는 `domain/DocumentFacts`가 정한다.
