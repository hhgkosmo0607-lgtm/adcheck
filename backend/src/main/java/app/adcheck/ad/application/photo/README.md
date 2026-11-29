# photo — 카드 사진 흐름

| 파일 | 역할 |
| --- | --- |
| `PhotoPlanner.java` | PhotoPickerAi로 사진 고르기(혼합형 포함). 표지는 맨 앞 사진으로 고정(`PhotoSelection.withCover`), 혼합형은 `fitMixed`로 규칙 맞추기. AI 실패 시 종류대로(혼합형은 forMixed), 여러 제품은 도메인 규칙으로 안 쓴 제품 사진부터 보완. ALL 옵션은 남은 사진도 채움(혼합형 제외) |
| `CardImages.java` | 사진 순서대로(`AdContext.photos`, 맨 앞이 대표), 여러 제품은 제품별로 번갈아 최대 15장 선택, 카드 사진(제품 위치 `AdPhoto.focus` 포함)·로고 읽기, 광고 옵션과 공통 `RenderInput` 조립(`renderInput`). 위치가 없는 예전 사진은 `PhotoFocusFinder`로 사용자 AiCaller 문맥을 넣은 스레드에서 사진마다 한 번 동시에 찾아 채운다(실패하면 위치 없이). 파일·누끼·캐시는 PhotoSource에 맡김 |

스프링·JSON·파일 저장소를 직접 쓰지 않는다. PhotoPlannerTest는 AI 선택·중복·제외·실패·장수·모두 쓰기·여러 제품의 반복 순서·사진 없는 제품을 확인한다. 파일 연결은 RequestToPreviewFlowTest·SubjectFlowTest로 확인한다.

`CardImagesTest.java`는 제품 위치를 렌더러에 전달하고, 위치 없는 예전 사진·지운 사진을 처리하며 같은 사진을 한 번만 읽는지, 위치 없는 사진은 한 번만 찾고 못 찾으면 위치 없이 두는지, 공통 그리기 입력의 문안·브랜드·제품·배치 씨앗·옵션을 확인한다.

`CardImages.options`는 브리프의 `CreativeChoice`와 확정한 `Look.cardStyle`을 렌더링 옵션에 그대로 전달한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

## 방향별 흐름과 지시문 v2

`PhotoPlanner.java`는 제작 시 받은 방향을 PhotoPickerAi와 `PhotoSelection`에 전달한다. 예전 메서드·AI 실패 시 종류별 배정·여러 제품 배정은 유지한다.

`PhotoPlanner.java`는 틀의 `aiPicksPhotos` 정책이 꺼져 있으면 `PhotoSelection.inOrder`로 배정한다. `CardImages.photos(ctx, aiPicksPhotos)`는 이때 카탈로그 업로드 순서를 보존한다. 사진만 구성의 사진 AI 사용량은 null이다. `PhotoPlannerTest`로 확인한다.

`PhotoPlannerTest`는 12장 중 앞 10장만 쓰며 뒤의 대표 사진을 끌어오지 않는지도 확인한다.

`PhotoPlanner`는 혼합형에서도 AI가 사진을 고르고, 같은 사진을 반복하지 않는다. `CardImages.options`는 후기·혜택 자료를 렌더러까지 전달한다.

`CardImages.options(Brief, cutoutCards)`: 브리프를 받아 꾸밈 옵션과 함께 `MixedLayout.specs`(상세 정보 사본)를 렌더러에 넘긴다. 제작(`GenerateAd`)·새 버전(`ContentVersions`)이 같이 쓴다.

`PhotoPlanner`는 `requiresRolePhotos` 정책에 따라 역할별 사진 선택을 쓰고, 그 구성에는 사진 전부 채우기를 적용하지 않는다.
