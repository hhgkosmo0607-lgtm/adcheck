# ai — 광고 AI 연결

| 파일 | 역할 |
| --- | --- |
| `PromptAssembler.java` | resources/prompts/v1·v2의 지시문을 캐시하고 단계별 입력·표지 패턴·타깃 상황 힌트 조립. 공개 메서드는 유지하고 카드 틀 규격은 TemplateSpecText로 위임 |
| `AdContextText.java` | 브랜드·제품·사실·말투와 여러 제품·주제의 공통 문맥을 글로 조립. 말투 줄은 존댓말이면 "존댓말(해요체…, 설명서체 금지)", 격식·습니다를 고른 브랜드만 습니다체 (패키지 전용) |
| `TemplateSpecText.java` | 카드 틀의 역할·칸·글자 수 규격을 글로 조립 (패키지 전용). 혼합형 특징 카드 줄 끝에 `[이 카드는 fact_NN만: factIds=[fact_NN]]`을 붙인다. 칸이 없는 카드(혼합형 사진 카드)는 "글 없음 (slots는 빈 목록 [])"으로 쓴다 |
| `PromptText.java` | 지시문 구역과 빈 값의 공통 표기 (패키지 전용) |
| `PromptCopyAi.java` | CopyAi 구현. AI 호출·JSON 해석, 전체 응답에서 요청한 카드 선택·문자열 카드 번호 해석, 깨진 기획을 빈 값으로, 깨진 표지 후보만 제외. 값·사용량은 AiReply로, 실패 사용량은 AiFailure로 전달 |
| `BriefNormalizer.java` | BriefReaderAi 구현. 요청 문장 → 브리프 항목, 실패 시 빈 값으로 되묻기 |
| `PromptPhotoPicker.java` | PhotoPickerAi 구현. 사진 자리가 없는 카드(`CardSpec.textOnly`)에는 고른 사진을 넣지 않는다. 사진을 줄여 AI에 보내고 선택 답 해석·없는 사진·중복·제외·제품 소유 검사. 표지를 맨 앞 사진으로 정하는 구성이면 표지 칸을 "정해짐"으로 알리고, 혼합형이면 한 사진 한 번·생활 장면 카드는 사용 장면 사진만이라고 안내한다 |
| `CardDesigner.java` | DesignerAi 구현. 카드 HTML·CSS 만들기·고치기, 사진과 채울 자리 전달, 읽기 실패 시 null. 호출이 실패해도 실패한 시도의 사용량 줄(토큰 0, 청구 금액)을 남긴다 |

AI 호출·JSON 해석은 여기서만 한다. 호출은 `AiUsages.call`로 해서 실패한 시도(예비로 넘기기 전 포함)의 사용량 줄도 모은다. 지시문은 바꾸지 않는다. CopyEngineTest·PhotoPlannerTest·CardDesignerTest로 기존 응답·흐름을 확인한다. 브리프 연결은 RequestToPreviewFlowTest로 확인한다.

`PromptAssemblerTest`는 한 제품·여러 제품·주제·화장품의 모든 단계 호출을 `src/test/resources/prompts-golden/`의 분리 전 기준 파일과 비교한다. system·user의 공백과 줄바꿈, 단계·JSON 여부·온도·이미지까지 확인한다. 기준 파일은 분리 후 고치지 않는다.

예시 선택이 있으면 `AdContextText`와 `PromptAssembler`가 기획·카피·카드 재작성·문구 수정·디자인에 같은 `CreativeChoice` 지시를 넣는다. 선택이 없으면 기존 프롬프트를 유지한다. 원본 인스타 이미지나 문구는 전달하지 않는다. 분위기가 자동이 아니면 디자인 호출에 "카드 분위기" 단락을 참고로 넣는다(`chosenMoodReachesDesignAsHintButAutoDoesNot`).

`AdContextText.creativeInstructions`는 광고별 필수 표시와 비교 사실 번호를 기획·문안·다시 쓰기·수정·검수·디자인에 같은 말로 전달한다. 후기·혜택은 `CreativeMaterials`에서 만든 사실 번호로 기존 사실 검사를 따른다.

`CreativeChoiceText.java`는 예시 선택의 한국어 AI 지시문을 만든다. 도메인은 방향·배치·사진 규칙만 보관한다. `CreativeChoiceTextTest`로 배치·영역·조건 문구를 확인하고 기존 `PromptAssemblerTest`와 prompts-golden은 그대로 유지한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

## AI 사용량

`BriefNormalizer.java`는 응답 사용량을 파싱 전에 모아 JSON 실패에도 돌려준다.

## 방향별 흐름과 지시문 v2

`PromptAssembler.java`는 `adcheck.prompts.version`(기본 v2)을 쓰며 v1 생성자로 비교할 수 있다. `CreativeChoiceText.java`는 choice-v1 문자열을 유지하고 choice-v2의 단계별 글을 `prompts/v2/directions`에서 읽는다. `AdContextText.java`는 기획·카피 단계를 구분하고 검수·디자인도 각각의 지시를 받는다. `PromptPhotoPicker.java`는 선택 방향의 사진 규격과 우선 종류를 전달한다. 테스트: `PromptV2Test.java`와 `prompts-golden-v2`(6방향 × 기획·카피·검수·디자인), `PromptAssemblerTest.java`의 v1 고정 파일 비교.

`PromptAssembler.java`는 카드 글 작성 정책이 꺼진 틀에 `caption-only.md`를 사용한다. 이때 장르별 카드 지시 대신 브랜드·제품·사실·말투·대상·참고 사항을 넣는다. v1·v2 모두 같은 전용 지시문이 있다.

`AdContextText.mixed`는 기획·문안·재작성·수정·검수에 혼합형 역할 안내와 보존할 자료를 전달한다. v1도 같은 혼합형 규칙 파일을 사용한다.

`AdContextText.userNotes`는 예전 notes의 생활 장면 안내·"빠지는 카드:" 줄을 AI 입력에서 뺀다. 일반 작성·사진만 캡션 작성 모두 같은 정리 함수를 쓴다. `PromptAssemblerTest`가 사용자 문장 보존과 두 지시문 버전을 검사한다.

`AdContextText.mixed`: 혼합형에 상세 정보가 있으면 "상세 정보 카드의 표 항목" 절에 **항목 이름만** 넣는다. 값은 서버가 그대로 그리므로 AI가 다른 카드의 주장으로 쓰지 않게 보이지 않는다.

`PromptCopyAi.draft`는 카피 응답의 `coverCandidates`를 최대 8개 읽는다. 깨진 후보만 버리고 원래 카피는 보존한다. `PromptAssembler.reviewCovers`는 후보를 독립된 표지로 검사해 후보 번호별 지적을 받는다. 후보 생성·채점은 기존 COPY 한 번에 함께 받는다.

`AdContextText`는 `fixedCardFlow`, `PromptPhotoPicker`는 `requiresRolePhotos`·`screenPhotos` 정책으로 구성·사진 지시문을 고른다. 틀 종류를 직접 비교하지 않는다.

`AdContextText`와 `PromptAssembler`는 `Brief.targetDisplay`로 타깃·타깃 상황 힌트를 표시한다. 광고 만들기에서 비워 보낸 대상은 누구나로 쓰며 저장된 제품·브랜드 대상으로 바꾸지 않는다. `PromptAssemblerTest`가 지시문 두 버전의 기획·작성·카드 다시 쓰기·사진만 캡션과 브리프 저장 왕복을 검사한다.

`AdContextText.materials`는 재료가 있을 때만 "광고 재료 (참고)" 칸을 만든다. 출처와 문장을 보여 주고 수치·효능·인증은 사실 목록에 있을 때만 사용하며 factIds에는 넣지 않도록 안내한다. 기획·일반 카피·혼합형은 공통 문맥, 사진만 캡션은 `PromptAssembler.copy`에서 같은 조립 함수를 쓴다. 재료가 없는 입력과 고정값 파일은 유지한다. 테스트: `AdMaterialTextTest.java`.
