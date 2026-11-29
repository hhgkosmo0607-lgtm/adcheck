# context — 광고가 받는 재료

| 파일 | 역할 |
| --- | --- |
| `AdMaterials.java` | 제품별 원본 재료, 사실 번호 접두어·주제 사실·단일 제품 판단을 적용해 AdContext 조립 |
| `AdContext.java` | 브랜드·제품 목록·사실·사진, 기본 타깃·사실 번호 조회·로고를 뺀 사진을 순서대로 `photos`(맨 앞이 대표, 표지 고정은 `photo/PhotoSelection.withCover`)·photoCount·사용 장면 sceneCount·저장 전 타깃 사본 withProductTarget |
| `AdBrand.java` | 광고용 브랜드, Tone·Design·Category, 이번 광고의 색 적용. Design.cardStyle은 기억한 분위기 이름이며 options·색 사본에서도 보존 |
| `AdProduct.java` | 광고용 제품 이름·가격·링크·타깃·장르·상세 정보(`ProductSpecs`, 혼합형 상세 카드용). `withSpecs`는 사본. `displayPrice`는 숫자·쉼표·공백으로만 된 가격을 원 단위 쉼표 표시로 바꾸고 저장 값은 보존 |
| `AdFact.java` | 사실 번호·내용·근거, hasEvidence, `showsUse`(쓰임이 드러나는 사실인지: 숫자+단위·원단·소재·컬러·크기 같은 사양이 아니면 참. 혼합형 특징 카드가 먼저 고른다) |
| `AdPhoto.java` | 광고용 사진 정보, Kind(LOGO·PRODUCT·SCENE·DETAIL)·선택 피사체 위치(`PhotoFocus`). 기존 생성자는 위치 없이 만들 수 있음 |

브랜드·제품 저장소 값은 `catalog/application/CatalogForAds`에서 이 값으로 바꾼다. 다른 업무 모듈이나 스프링·JSON을 쓰지 않는다. 기존 브리프·검수·사진 테스트로 확인한다.

`AdBrand`는 record이며, 생성할 때 `forbiddenTerms`가 있으면 `List.copyOf`로 수정할 수 없는 사본을 보관한다. 입력 목록을 나중에 바꿔도 브랜드의 금지어는 바뀌지 않는다. `null`은 그대로 둔다. `withColor`는 원본을 바꾸지 않고 이번 광고의 색을 반영한 사본을 만든다.

`CreativeMaterials.java`: 광고별 자료를 현재 제품·사실·근거와 대조하고 후기·혜택을 검수 가능한 사실 번호로 만든다. `applyForNew`는 새 요청·생성에서 한국 날짜로 지난 혜택을 막는다. 기존 광고의 수정·사진 교체는 `apply`로 종료일 검사 없이 나머지 자료를 대조한다. 이번 광고의 가격만 바꾼다. 캡션 필수 표시는 프롬프트와 자동 검사가 함께 사용한다. 비교의 단위·조건 일치와 출처 진실성·권리는 사용자 확인이며 외부 검증하지 않는다.

자료 종류는 `CreativeMaterials.material`의 sealed switch 한 곳에서 고른다.

| 파일 | 역할 |
| --- | --- |
| `CreativeMaterial.java` | 자료 대조·새 제작 검사·문안 검사 공통 계약, 캡션 필수 표시 검사 |
| `ComparisonMaterial.java` | 제품 순서·사실 근거·기준일 대조, 비교 사실 번호 사용 검사 |
| `ReviewMaterial.java` | 단일 제품 대조, 후기 사실 만들기 |
| `OfferMaterial.java` | 단일 제품 대조, 혜택 사실·가격·구매 링크 사본, 새 제작의 종료일 검사 |

`AdProduct.withTarget`·`withPrice`·`withSalesUrl`은 기존 제품을 바꾸지 않고 이번 광고용 사본을 만든다. 테스트: `CreativeMaterialsTest` (방향↔자료 불일치·종류별 대조·캡션 누락·종료일).

## 방향별 흐름과 지시문 v2

`CreativeMaterial.java`·`ComparisonMaterial.java`·`ReviewMaterial.java`·`OfferMaterial.java`는 브리프 버전을 받아 choice-v2의 카드 필수 표시도 검사한다. 기준·단위는 CRITERION, 제품별 비교 사실 번호는 해당 COMPARE, 후기 원문은 QUOTE, 가격·기간은 TERMS다. 누락은 해당 카드 body 위치로 돌려준다. 문제에는 넣어야 할 원문(필수 표시 문구·비교 사실 번호)도 담아, 고치기 횟수를 다 쓰면 `CopyFallback`이 그 원문을 그대로 붙인다. 캡션·종료일 정책은 그대로다.

`CreativeMaterials.java`: 자료를 적용하기 전에 `CreativeChoice.materialProblem()`을 호출해 새 후기의 카드 원문 상한을 쉬운 요청 오류로 돌려준다. 요청 저장보다 먼저 검사한다.

`CreativeMaterials.java`는 저장 전에 비교 기준 30자·단위 20자도 검사한다. 버전을 `OfferMaterial`에 전달하며 `requiredText()`를 통해 캡션·조건 카드·혜택 사실·지시문이 같은 가격 표시를 쓴다. choice-v2만 가격에 쉼표를 넣고 choice-v1 캡션 검사는 예전 표시를 유지한다.

`CreativeMaterials.applyLookForNew`·`applyLook`는 예전 예시 자료와 `Look.extras` 자료를 같은 객체로 대조한다. 새 생성만 혜택 만료를 검사하고 기존 광고 편집은 원문·가격·기간·조건 보존 검사를 유지한다.

`ReviewMaterial`·`OfferMaterial`은 틀의 `supportsExtras` 정책으로 후기·혜택 카드 필수 표시를 검사한다. 혜택 조건 수는 `requiredOfferTexts`가 정한다.

`AdMaterial.java`는 판매 페이지(PAGE)·사진(PHOTO)의 참고 문장과 원문 인용을 보관하는 불변 값이다. `AdContext.materials`는 사실과 공백·대소문자만 다른 중복을 빼고, 60자 이내 문장을 최대 8개 복사해 보관한다. `withMaterials`·`withProductTarget`·후기·혜택 적용 사본에서도 재료를 보존한다. 재료는 사실 번호를 만들지 않는다. 테스트: `AdMaterialTest.java`.
