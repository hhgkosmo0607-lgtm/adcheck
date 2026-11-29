# architecture — 설계 규칙 검사

| 파일 | 검사 |
| --- | --- |
| `ArchitectureTest.java` | 계층·모듈 의존 방향과 공유 영역의 경계 |
| `ModuleCycleTest.java` | 업무 모듈 사이 순환 의존 |
| `EnumSpreadTest.java` | 그 밖의 모든 업무 enum(도메인 패키지의 enum) 상수를 고르는 클래스가 기준 목록(`src/test/resources/architecture/enum-constant-access.txt`)보다 늘지 않게. 목록에 있는데 더는 안 쓰는 줄도 실패 |
| `ClassSizeTest.java` | 메인 코드 파일 하나는 300줄까지. 이미 큰 파일은 기준 목록(`large-classes.txt`)의 줄 수보다 늘지 않게 |
| `ObjectDesignTest.java` | Genre·CreativeChoice.Direction·TemplateType 상수와 TemplateType 종류 질문 호출·메서드 참조 허용 목록, main 코드의 전체 경로 참조 금지, 도메인 현재 시각 읽기 금지, record 컬렉션 수정 차단, 자동 규칙 이름 문자열 비교 금지 |

ArchUnit은 main 클래스만 읽고 테스트 클래스는 제외한다. `ObjectDesignTest`는 enum 상수 필드 접근과 틀의 종류 질문 호출·메서드 참조를 조사한다. 틀 상수는 TemplateType·MixedFlow·Genre·BriefAssembly, 종류 질문 `mixed`는 TemplateType·MixedFlow에서만 쓴다. 다른 호출 곳은 동작 차이를 묻는 정책 메서드를 쓴다. 정책은 장르 값·브리프 조립/추천·법규·AI 지시문에 모으고, 앱 캡처·누끼 정책은 Genre에 두며 GenerateAd·ContentVersions가 같은 정책을 쓴다. enum switch용 중첩 클래스는 소속 정책 기준으로 검사한다. 카드 역할 상수는 CardRole 자체·카드 구성(TemplateType·CardFlow·MixedFlow·MixedLayout·AdSubject)·자료별 카드(Comparison·Offer·ReviewMaterial)·역할별 글 검사(CopyValidator·CopyQuality·FallbackEdits·CopyNormalizer)·역할별 HTML(CardHtml·MixedCardHtml)에서만 고른다. 렌더링·사진·AI 지시문은 CardRole 정책 메서드를 쓴다. main 코드에 틀 이름 문자열(`"APP_SHOWCASE"` 등)이 있으면 실패한다.

소스 검사는 main 자바의 package·import 줄 밖 `app.adcheck.`와 `java.util`·`java.time`·`java.io` 전체 경로 참조를 막는다. MeController는 API 입력 record와 업무 유스케이스가 모두 DeleteAccount여서 업무 유스케이스 경로만 예외다. BrandController의 같은 이름 PhotoView는 ManageProducts.PhotoView로 쓰므로 예외가 없다.

새 클래스가 종류 상수로 분기해 `EnumSpreadTest`가 실패하면, 먼저 enum 메서드나 작은 정책 객체로 모을 수 있는지 본다. 그 자리가 맞을 때만 기준 목록에 줄을 더한다.

실행: `cd backend && ./gradlew test --offline --tests 'app.adcheck.architecture.*'`

`ObjectDesignTest.java`: 방향 정책 허용 목록에 CardFlow가 포함된다.

`ObjectDesignTest.java`의 장르 정책 목록에는 분위기를 고르는 CardStyle이 포함된다. 카드 분위기별 장르 기본값을 다른 유스케이스에 흩뜨리지 않는다.

`ObjectDesignTest`는 모든 도메인 record 중 List·Set·Map 필드를 가진 값을 만들어 원본 컬렉션 수정과 접근자 수정을 실제로 시도한다. 제약이 있는 CreativeChoice·Comparison은 유효한 시험 입력을 사용한다. 새 값의 생성 제약이 생기면 해당 입력도 맞춘다. 도메인의 java.time now/system Clock·System 시각 읽기도 막는다.

자동 규칙의 rule·ruleLabel·ruleName 직접 문자열 비교와 자동 규칙 이름을 쓴 문자열 switch도 막는다. 예전 JSON 이름을 enum으로 읽는 경계 변환과 AI 법규 이름 목록은 유지한다.

`ArchitectureTest.java`는 `page` 모듈도 본다: `page.domain`은 자기 모듈과 shared만(A1), page는 ad·publishing·notification·account를 전혀 모르고 catalog는 공개 조회 `catalog.application.api`만 쓰며(A4 `a4_pageKnowsOnlyCatalogApiAndShared`), ad·catalog·publishing·notification·account·shared·platform 어느 것도 page를 모른다. 세 결과물이 같이 쓰는 질병·치료 표현 목록은 `shared.domain.wording`, 제품 업종은 `shared.domain.ProductLine`에 있다. `enum-constant-access.txt`에는 page의 enum 상수를 고르는 자리(Block·PageRules·PageAssembly·Finding·Page·MakePage·PageRequests·PageJob·PagePrompts)를 이유와 함께 더했다.

`enum-constant-access.txt`에 내 저장소 흐름의 자리 9줄을 이유와 함께 더했다: 문서 작업의 종류·상태·단계·사용량(`DocumentJob`·`ManageDocuments`·`ProductDocument`·`ReadDocument`·`DocumentFactExtractor`), 받은 글 검수(`TextReview`의 규칙·본문 구역, `ReviewText`의 사용량). 사실의 상태(`BrandFact.Status`)는 `BrandFact`의 메서드로만 바꿔 줄을 더하지 않았다. 규칙은 느슨하게 하지 않았다.

`enum-constant-access.txt`에 제품 업종 2줄을 더했다: `ProductLine -> Genre`(장르마다 업종), `ProductLine -> PageCategory`(구성마다 업종). 예전에는 page·web이 장르 이름을 글자로 비교했다. 둘 다 enum 생성자 값이라 분기가 퍼지지 않는다.

`enum-constant-access.txt`의 사진 종류 줄을 1줄 줄였다: 사진 규칙을 `PhotoSelection`(배정·보정)과 `PhotoPlan.replaceable`(교체 가능 여부)로 모으면서 `AdPhoto$Kind -> PhotoAccess`·`PhotoAdjustment` 2줄을 빼고 `AdPhoto$Kind -> PhotoPlan` 1줄을 더했다. `ObjectDesignTest` 허용 목록은 바꾸지 않았다(혼합형 특징 사실 규칙은 그대로 `MixedFlow` 안에 있다).
