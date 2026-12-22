# ad/domain — 광고의 값과 규칙

엔진·렌더러·API·화면이 함께 쓰는 규격. 화면 TypeScript 타입은 여기서 자동 생성한다 (`web`: `npm run gen:api`). 프레임워크를 쓰지 않는 순수 규격이다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `Brief.java · BriefDraft.java · BriefField.java · BriefQuestion.java` | 규격 1: 브리프 (목적·틀·핵심 메시지·근거·타깃·말투·Look·장르·장수), 정규화 중 상태, 되묻기 질문 |
| `CopyResult.java · CardCopy.java · SlotCopy.java` | 규격 2: 카피 결과 (카드별 칸 문장·사실 번호·일반 지식 표시, 캡션, 해시태그) |
| `CoverOption.java` | 표지 다른 안 (훅 유형·제목·부제·근거 사실 번호). 예전 카피에 목록이 없으면 빈 목록 |
| `JobStage.java` | 규격 3: 화면 표시 단계 (작업 상태는 `shared/domain/JobStatus.java`) |
| `TemplateType.java · CardSpec.java · SlotSpec.java · CardRole.java · PhotoKind.java` | 카드 틀(제품 소개형·룩북형·서비스 소개형·정보형), 카드·칸 규격(최대 글자 수), 장수 조절(3~10). `CardRole`은 역할별 차이를 정책 메서드로 답한다: `showsBrand`(표지·구매 안내의 브랜드 이름), `adaptsPhotoPanel`(혼합형 장점의 사진 칸 조절), `purchaseInfo`(구매 안내·혜택 조건), `fixedLayout`(표지·구매 안내: 배치 고정·진한 색·로고), `carriesProduct`(구매 안내 제품·가격), `takesSparePhotos`, `numbered`(장점·지식 순번), `bleedsPhoto`(표지·장면 꽉 채우기), `besideProduct`(제품 등장·장점 옆 글), `scenePhotoOnly`(장면 사진만), `fallsBackToProductPhoto`(후기는 제품 사진으로 대신), `needsContentFact`(사실이 필요한 내용 카드), `checksBodyStyle`(후기·조건 원문은 말투 보존). 렌더링·사진·AI 지시문은 상수 대신 이것을 쓴다 (`ObjectDesignTest` 허용 목록) |
| `CardAdjustment.java` | 요청 장수·근거 수·결정 장수. 같은 값에서 AI 참고 문장과 결과 안내를 만든다. BriefDraft·Brief의 사본과 완성·저장 과정에서 보존한다. 예전 JSON에 값이 없으면 장수 조절 안내는 없다 |
| `CardCount.java` | 카드 장수 범위·자동 계산·단일 제품의 내용 카드 상한·장수 조절 안내·초안 자르기. API·DB는 숫자 또는 null 유지 |
| `Genre.java · Goal.java` | 광고 장르와 목적. 광고 꾸밈은 `look/Look.java`, 공통 사진·글 배치 옵션은 `shared/domain`의 `PhotoUse.java`·`TextLayout.java`를 쓴다. 광고별 꾸밈(색·존댓말·이모지)과 광고 옵션(사진 쓰는 방식 `PhotoUse`: AI가 고르기/전부, 글 배치 `TextLayout`: 자동/사진 위/따로, 가격 표시, 누끼). 비어 있는 옵션은 브랜드에 기억된 값, 없으면 기본값 |
| `AdSubject.java` | 제작 대상(제품 소개 / 주제 정보글), 입력 유효성 검사·오류 문구와 단일 제품 판단, 제품 순서·주제 자료·참고 사진. 여러 제품은 제품마다 내용 카드를 배정하고, 주제는 지식 카드 뒤에 선택한 제품을 연결한다. Brief·BriefDraft·CopyResult에 선택 항목으로 저장하므로 예전 JSON은 그대로 읽는다. 쓰지 않는 topicOnly 메서드는 제거했다. |

`CopyNotice.Kind.blocksAutoPublish()`가 게시 차단 여부를 판단하고 `Content.needsCheck()`가 이를 조회한다. `STYLE`은 게시를 막지 않고 `CHECK`는 확인이 필요하다.

## 규칙·주의

- `CopyResult.withCards`·`withCaption`·`withHashtags`·`withCoverOptions`는 고른 값만 바꾼 사본을 만든다
- `CardCopy.needsProfileLink`는 제목·부제·본문에 ‘프로필 링크’(공백 없이 쓴 글 포함)가 없을 때만 고정 안내 줄을 넣게 한다. 기본 틀·혼합형·AI 디자인이 함께 쓴다
- `CardCopy.withSlotText`는 칸의 글만 바꾸고 사실 번호·일반 지식 표시는 유지한다
- `CardCopy.withOnlyFact`는 근거를 사실 하나로 좁힌 사본이다 (그 사실을 쓴 칸만 번호를 남긴다)
- 칸별 최대 글자 수는 엔진(검사)과 렌더러(넘치면 실패)가 같은 값을 쓴다
- 규격을 바꾸면 `npm run gen:api`로 화면 타입을 다시 만든다

## 테스트

- `ad/domain/CardPolishTest`: 모든 역할의 브랜드·사진 칸 정책, 제목·부제·본문의 구매 안내 유무·공백·빈 문안
- `ad/domain/DomainOwnershipTest`: 중첩 Plan 카드·사실 번호와 RenderInput.Image의 입력·출력 바이트 사본, nullable 목록 유지
- `ad/domain/DomainRulesTest`: 대상 입력 경계·오류 문구, 원본 사실 보존·광고 조립, 칸·태그 수정·표지 근거 교환
- `ad/domain/CardCountTest`: 자동 장수·사진 맞추기·제작 대상별 최소·범위와 오류 문구·초안 자르기
- `ad/domain/TemplateCardCountTest` 모든 틀 × 3~10장

## 값·규칙 위치

- `Content.java`: 결과물 한 버전. `notices`는 코드가 정리한 곳 안내, `needsCheck`는 확인이 필요한 곳이 있는지(있으면 자동 게시 안 함). `AdRequest.java`: 제작 요청 한 건.
- `CopyNotice.java`: 자동 검사를 끝까지 통과하지 못해 코드가 정리한 곳 한 줄 (FIXED 자동으로 고친 곳·DROPPED 뺀 카드·CHECK 확인이 필요한 곳·STYLE 다듬으면 좋은 문구). CHECK만 게시 전 확인이 필요하다. `carried`는 다음 버전에 넘길 때 사용자가 고친 칸의 안내를 거둔다
- [look](look): 이번 광고의 꾸밈·예시·비교·후기·혜택 자료.
- [context](context): 광고용 재료 AdContext·AdBrand·AdProduct·AdFact·AdPhoto.
- [check](check): 자동 검사·법규·말투 규칙.
- [write](write): 기획·검수·제작 결과와 실패.
- [shared/domain/ai](../../shared/domain/ai): 모듈이 함께 쓰는 AI 단계·사용량.
- [brief](brief): 브리프 채우기·되묻기.
- [photo](photo): 사진 선택 규칙.
- [render](render): 그리기 입력·디자인·색·배치·시드 계산.

자바 표준과 광고·shared의 값만 쓴다. 스프링·JDBC·JSON·HTTP를 쓰지 않는다. 직렬화 어노테이션은 없다. 구조는 `architecture/ArchitectureTest`, 동작은 기존 단위·흐름 테스트로 확인한다.

`CardCopy.withSlot(SlotCopy)`은 사실 번호·일반 지식 표시를 포함해 같은 이름의 칸 전체를 바꾼 사본을 만든다. 부분 수정은 이 메서드를 사용한다.

`Genre.DEFAULT`·`orDefault`가 기본 장르를 정한다. `Brief.usesCutout`은 선택 옵션과 장르 허용을 함께 판단한다. 테스트 전용 짧은 브리프 생성은 `Samples.createBrief`에 두고 도메인은 정식 생성자만 제공한다.

`Genre.allowsCreativeChoice`가 앱 캡처와 광고 예시 선택의 호환 여부를 정한다. `allowsCutout`·`screenCapture`는 누끼 허용·화면 캡처 모드를 정한다. 누끼 여부는 `Brief.usesCutout`, 화면 캡처는 공통 그리기 입력(`CardImages.renderInput`)이 이를 쓴다. 새 요청의 브리프 규칙은 `brief/BriefAssembly.java`가 맡는다.

## 방향별 흐름과 지시문 v2

`CardFlow.java`가 `choice-v2`의 방향별 순서·사진 종류·가운데 칸과 특징 중복 검사를 맡는다. `Brief.specs()`가 이를 적용하고 `CopyResult.specs(choice)`는 저장 모양을 바꾸지 않고 같은 규격을 복원한다. `CardRole.java`는 비교 기준(CRITERION)·같은 기준 대조(COMPARE)·후기 인용(QUOTE)·혜택 조건(TERMS)을 정의한다. 선택 없음·choice-v1은 기존 틀 그대로다. 테스트: `CardFlowTest.java`의 6방향 명세·2~10장 경계·제품 2~8개 연결·필수 표시 위치·사진 배정·예전 JSON.

`CardFlow.java`: choice-v2의 QUOTE·CRITERION은 사진 없는 글 카드다. 후속 장점 카드의 사진 종류는 유지한다.

`CardFlow.java`는 choice-v2 혜택 본문 길이를 쉼표가 포함된 가격·기간으로 확보한다.

`TemplateType.java`의 PHOTO_ONLY(사진만)는 직접 선택 전용이다. `autoSelectable`·`plansCards`·`aiDesign`·`aiPicksPhotos`·`writesCardCopy`·`cardsForPhotos`·`minimalPhotos`·`captionsPhotos`가 제작 차이를 정한다. 표지(제목 30자·부제 20자) 뒤에는 칸 없는 PHOTO 카드만 반복한다. `CardCount.forPhotos`는 사진 2장 이상, 최대 10장으로 맞춘다. `CopyResult.reviewCopy`는 이 구성의 캡션·해시태그만 남긴 검수용 사본이다. `TemplateCardCountTest`가 사진 1·2·10·12장과 추천 제외를 확인한다.

`TemplateType`의 `fixedCardFlow`·`assignsFeatureFacts`·`supportsExtras`·`usesRoleSlots`·`requiresRolePhotos`는 카드 흐름·사실 배정·추가 자료·역할별 칸·사진 제약을 정한다. `requiredOfferTexts`는 혜택 카드 필수 조건 수, `canRemovePhotoForText`는 넘침 때 사진 제거 허용, `screenPhotos`는 화면 캡처를 제품 사진으로 다루는 정책이다. 종류 질문 `mixed`는 TemplateType·MixedFlow에서만 쓴다.

`MixedFlow.java`가 혼합형 순서·역할별 규격·특징 카드 사실 배정과 검사를 맡는다. 장수·구성 값만으로 정하는 `specs(facts, scene, details, photo, extras, count)`(count가 null이면 모두)·`spec`은 정적 순수 함수이고, 브리프 하나에 대한 답(`cardSpecs`·`featureFacts`·`canDrop`·`drop`·`fitTo`·`keepFeatureFacts`·`validate`)은 `new MixedFlow(brief)`의 메서드다. 혼합형은 룩북·소개·정보·사진 모양을 섞는다: 표지 → 특징 1(소개형: 위 사진·아래 글) → 사진(사진형: 글 없음, 제품 사진 `PHOTO_CARD_MIN_PHOTOS`=3장 이상) → 특징 2(정보형: 사진 자리 없는 `INFO_FEATURE`, 글만) → 생활 장면 → 특징 3(룩북형: `CardRole.bleedsAsFeature`, 사진 꽉·띠 위 글) → 상세 정보 → 후기 → 혜택 또는 구매 안내. 장수를 줄이면 특징 3 → 상세 → 사진 → 특징 2 → 장면 → 후기 순서로 뺀다. 저장된 카드의 규격은 `spec(CardCopy)`가 사진 자리가 없는 특징(`CardCopy.textOnly`)을 정보형으로 읽는다. 사진 자리 유무는 `CardSpec.textOnly`·`CardCopy.textOnly` 이름으로만 묻는다(사진 배정·AI 사진 고르기 공통). 몇 번째 특징을 룩북 모양으로 그릴지는 `PlacementPolicy.choose(..., roleOrdinal, ...)`가 `CardRole.bleedsAsFeature`로 고른다. 새 브리프의 `BriefAssembly.resolveMixed`는 근거 있는 사실·사진·상세 정보로 장수 범위를 검사하고 MixedLayout 사본을 만든다. 사실 사본은 쓰임이 드러나는 사실(`AdFact.showsUse`)을 숫자 사양·소재·색보다 앞에 둬서 특징 카드가 밋밋한 사양부터 쓰지 않게 한다. `featureFacts()`가 특징 카드 번호마다 서로 다른 사실을 정한다(핵심 사실 먼저, 나머지는 저장 순서). `keepFeatureFacts`는 본문이 정해 준 사실을 썼으면 그 카드의 근거 번호를 그 사실 하나로 좁히고(AI가 핵심 사실을 덧붙여도 통과), `validate(copy)`는 정해 준 사실 하나만 쓰지 않은 카드를 "특징 사실" 문제로 낸다. 사실 사본이 없는 예전 브리프는 카드마다 근거 하나·서로 겹치지 않음("특징 반복")만 본다. `CardCount.forMixedRange`로 최소 3장부터 근거 있는 특징 1~3개·사진 카드·장면·상세 정보·후기에 맞춘 추천 장수까지 고르게 한다. 고르지 않으면 추천 장수를 쓴다. `MixedFlow`의 `REMOVAL_ORDER` 한 곳에서 빼는 순서를 정하며(위 순서) 표지·특징 1·마지막은 남긴다. `Genre`는 API에서 틀을 생략한 생활용품·패션·화장품·식품의 단일 제품 기본을 혼합형으로 고르고, 여러 제품·예전 예시는 기존 틀을 유지한다. 혼합형은 AI 디자인을 호출하지 않는다. 테스트: `MixedFlowTest.java`.

`MixedLayout.java`는 특징 수(1~3)·생활 장면 유무·사진 카드 유무(`photoCard`, 예전 JSON은 false)·빠지는 역할과 이유(`Omitted`)·만들 때 근거 있던 사실 번호 사본(`facts`)을 불변 값으로 저장한다. `featureFacts(keyFactId, cards)`가 특징 카드 차례대로 쓸 사실을 고른다. 예전 JSON의 `facts`는 빈 목록이다. `Brief`·`BriefDraft`의 선택 필드이며 예전 JSON은 null이다. `new MixedFlow(brief).cardSpecs()`는 이 값과 브리프의 `cardCount`로 규격을 만든다. `MixedLayout.resolve`는 선택 장수로 뺀 카드에 “고른 장수에 맞춰 뺐어요”를 남기고 상세 정보 사본은 유지한다. null은 특징 1개·장면 없는 최소 구성으로 읽는다.

`CardRole.purchaseInfo()`: 구매 안내(CTA)·혜택 조건(TERMS)이 "마지막 제품 정보·가격 카드"인지 한 곳에서 정한다. 사진을 어둡게 깔고 글을 얹어도 되는 카드는 이 둘뿐이라, 기본 틀(`CardHtml`)과 AI 디자인 검사(`DesignPainter`)가 같이 쓴다.

상세 정보 카드: `CardRole.SPEC`(상세 정보). `MixedFlow.specs(facts, scene, details, photo, extras)`는 특징 3 뒤·후기 앞에 상세 카드를 둔다(디테일 사진 자리, 칸은 제목 18자 하나). `MixedLayout`에 만들 때의 제품 상세 정보 사본 `specs`(`shared.domain.ProductSpecs`)를 저장하고 `hasSpecs`로 상세 카드 여부를 정한다. 없으면 `omitted`에 "상세 정보가 없어 상세 카드는 빠져요". 예전 JSON은 빈 목록으로 읽는다. `CardCount.forMixed`도 같은 인자. 최대 구성은 9장(표지·특징 3·사진만·장면·상세·후기·혜택 또는 구매 안내)이다. 테스트: `MixedFlowTest.specsAndSceneCombinationsPlaceSpecCardAfterScene`·`legacyLayoutJsonWithoutSpecsReadsAsEmpty`.

`Brief.droppedFacts`는 코드 정리로 뺀 혼합형 특징 카드의 사실 번호다. 저장하지 않고 `Brief.fitTo(copy)`(`MixedFlow.fitTo`)가 결과 문안에서 다시 구한다: 특징 카드가 정해 둔 수보다 적으면 문안이 쓰지 않은 사실의 카드를 뺀 것으로 본다. `MixedFlow.cardSpecs`·`featureFacts`는 장수를 맞춘 뒤 뺀 특징 카드를 건너뛰어, 다시 만들기는 원래 장수로, 고치기·다시 쓰기는 뺀 장수로 검사한다. `MixedFlow.canDrop`은 정해 둔 사실이 있고 핵심 사실 카드가 아니며 특징 카드가 하나 이상 남을 때만 참이다. 테스트: `MixedFeatureFactsTest.stillWrongFactDropsThatFeatureCard`.

제품 사실을 쓰는 단일 제품의 내용 카드(표지·구매 안내·고민·사진 제외)는 근거 있는 사실 수를 넘지 않는다. 일반 지식으로 채우는 정보형은 제품 사실 수로 상한을 정하지 않는다. 룩북은 `TemplateType.contentCapacity`로 사실 수와 사진 수 중 적은 수를 쓴다. 틀 최소 장수를 우선하며 부족한 사진은 다시 쓸 수 있다. 혼합형·사진만·여러 제품·주제 장수는 각 흐름을 유지한다.

`Brief.preferredRegister`는 브리프 말투로 본문 끝맺음을 고른다: 친근·해요는 해요체, 격식·습니다는 습니다체, 명사는 명사형, 그 밖에 존댓말이면 해요체(광고 기본), 반말이면 본문 다수 말투.

`Brief.requestTarget`은 광고 만들기에서 빈 문자열로 보낸 대상을 “특정 대상 없음 — 이 제품을 살 만한 누구나”로 정한다. `targetDisplay`는 이번 광고 대상을 지시문에 표시한다. 대상을 보내지 않은 기존 요청(null)과 예전 브리프의 저장된 기본값 경로는 유지한다.

웹·앱의 새 광고 화면 기본 선택은 룩북형(앱 장르는 서비스 소개형·주제 글은 정보형)이며 명시한 틀을 서버에 보낸다. 이 화면 기본값과 `Genre.templateFor`의 틀 생략 요청 기본값을 구분한다.

`CopyResult.knowledge()`는 카드 번호·칸 이름·문장 순서를 보존한 일반 지식 목록이다. 응답과 편집 확인 승계가 함께 쓴다. `Content.totalCostUsd()`는 알려진 호출 비용을 더하고 사용량이 없는 옛 결과는 null로 유지한다. `Content.hasPublishableCardCount()`는 저장된 카드가 2장 이상·`TemplateType.MAX_CARDS` 이하인지 판단한다. 테스트: `ContentRulesTest.java`.

`Genre.stored`는 제품에 저장된 장르 이름(products.genre)을 읽는다 (없거나 모르면 기본 장르). `Genre.productLine`은 장르마다 제품 업종(`shared.domain.ProductLine`: 의류·화장품·식품·일반)을 정한다. 상세페이지 구성 추천의 유일한 기준이며 catalog가 글 모듈과 제품 상세 응답(`detailCategory`)에 담는다. 시험: `GenreLineTest`.
