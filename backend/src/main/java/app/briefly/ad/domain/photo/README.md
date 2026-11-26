# photo — 사진 선택 규칙

| 파일 | 역할 |
| --- | --- |
| `PhotoPlan.java` | 카드별 사진 번호·제외 이유·AI 사용량의 불변 사본 |
| `PhotoRules.java` | 사진 선택·보정·사용 범위 규칙의 공용 입구 |
| `PhotoSelection.java` | 사용자 사진 순서·종류별 배정(사진 자리 없는 카드 `textOnly`는 건너뜀)·혼합형 기본 배정·여러 제품의 미사용 사진 우선 배정·사진 수 때문에 장수를 늘리지 않는 장수 계산 |
| `PhotoAdjustment.java` | 대표 사진 교환·혼합형 중복/장면 보정(사진 자리가 없는 정보형 특징 카드에는 사진을 넣지 않음)·룩북의 빈 내용 사진 채우기·남은 사진 채우기 |
| `PhotoAccess.java` | 제품 소속·사진 교체 가능 여부·같은 제품의 배경 사진 선택 |

맨 앞 사진이 대표다. 사진만 구성은 사용자 순서를 그대로 쓰고 AI를 부르지 않는다. 표지에 사진을 쓰는 한 제품 광고는 맨 앞 사진을 표지로 고정하며 다른 카드에서 썼으면 교환한다.

혼합형은 한 사진을 한 번만 쓰고 장면 카드는 SCENE 사진만 쓴다. 장면 사진을 먼저 확보하고 후기 사진이 부족하면 제품 사진을 쓴다. AI가 뺀 사진은 보정 때 뒤로 미룬다. 교체도 중복·장면 규칙을 지킨다.

여러 제품은 사진 종류보다 안 쓴 사진을 먼저 고르고, 모두 쓰면 반복한다. 제품 카드의 사진과 배경은 그 제품의 것만 쓴다. 사진 전부 쓰기는 AI가 제외한 사진도 다시 쓰며, choice-v2는 사진 칸이 있는 카드만 채운다. QUOTE·CRITERION의 글 전용 규격을 유지한다.

제작 흐름은 `ad/application/photo/PhotoPlanner`, AI 답 해석은 `ad/adapter/out/ai/PromptPhotoPicker`가 맡는다. 정책은 AdPhoto·CopyResult·PhotoPlan만 받으며 기존 PhotoRules 호출은 유지한다.

## 테스트

`ad/application/photo/PhotoPlannerTest`: 대표 사진·사용자 순서·사진 종류·혼합형 중복/장면·여러 제품 배분·전부 쓰기·AI 실패 보완. `ad/domain/CardFlowTest`는 방향별 글 전용 카드와 사진 배정을 확인한다.
`PhotoRules.java`는 방향 선택을 받는 메서드에서 `CopyResult.specs(choice)`를 사용한다. 기존 메서드 호출은 선택 없음과 같고 제품별 순서·사진 연결은 AdSubject 규칙을 그대로 쓴다.

`PhotoRules.java`: choice-v2는 사진 전부 쓰기에서도 사진 종류가 없는 카드를 채우지 않는다. QUOTE·CRITERION의 글 전용 규격을 유지한다. 선택 없음·choice-v1은 기존 동작을 유지한다.

`PhotoRules.inOrder`는 사진만 구성에서 사용자가 정한 사진 순서를 그대로 쓴다. 사진 AI를 부르지 않으며 사용량은 null이다. `PhotoPlannerTest`로 순서·대표 사진·AI 호출 없음·사용량을 확인한다.

`PhotoRules.forMixed`(혼합형 AI 실패 때)는 사용 장면 사진을 먼저 확보하고 같은 사진은 한 번만 배정한다. 후기 사진이 부족하면 제품 사진을 찾고, 그마저 없으면 사진 없는 틀을 쓴다.

`replaceable`은 혼합형의 사진 교체에서도 같은 사진 한 번·장면 사진 종류를 검사한다. 장면 카드·후기 대체·남은 사진을 넣지 않는 구매 안내는 `CardRole`의 `scenePhotoOnly`·`fallsBackToProductPhoto`·`takesSparePhotos`로 묻는다.

## 맨 앞 사진 = 대표, 혼합형 AI

`PhotoRules.withCover`: 표지에 사진이 들어가는 구성이면(`fixesCover`, 여러 제품 광고 제외) 맨 앞 사진을 표지에 둔다. AI가 그 사진을 다른 카드에 골랐으면 표지에 있던 사진과 자리를 바꾸고, AI가 뺀 사진이어도 표지에 쓴다. `fitMixed`: 혼합형 결과를 한 사진 한 번·장면 카드는 SCENE 사진만으로 고치고, 장면 카드가 비면 안 쓴 SCENE 사진(AI가 뺀 것은 뒤로)을 넣는다. `PhotoPlannerTest`로 확인한다.

`PhotoRules`는 `requiresRolePhotos` 정책에 따라 사진 중복·장면 종류 제약과 교체 가능 여부를 검사한다.

룩북은 `TemplateType.fillsContentPhotos`에 따라 빈 내용 카드에 아직 덜 쓴 사진부터 넣는다. 사진 종류가 모자라면 다른 종류를 쓰고, 최소 장수를 채우려면 같은 사진을 다시 쓴다. 남는 사진 때문에 카드 장수를 늘리지는 않는다.
