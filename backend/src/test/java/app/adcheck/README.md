# 백엔드 테스트

`./gradlew test`는 내장 PostgreSQL과 가짜 AI로 돈다 (키·Docker 불필요). 폴더는 main 코드와 같은 구조다. 통과 개수는 [작업 기록](../../../../../../docs/progress/README.md)의 '지금 상태'에 적는다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `flow/DbCommentsTest.java` | 내장 PostgreSQL에 Flyway를 적용한 뒤 모든 업무 표·칸의 설명 누락·빈 설명을 검사 |
| `flow/SupabaseDirectAccessTest.java` | Supabase를 흉내 낸 별도 DB에서 로그인한 사용자가 표를 직접 읽고 쓰지 못하는지 (V36) |
| `flow/RestoreRunbookTest.java` | 배포 안내서의 DB 되살리기 SQL을 문서에서 꺼내 실제로 돌려 본다 |
| `support/` | 공통 도구: `Samples`(예시 브랜드·카피), `ScriptedLlmClient`(정해 둔 답을 주는 가짜 AI), `DemoLlmClient`, `EmbeddedDatabase`·`TestDatabaseConfig`(내장 DB 연결), `ApiTest`·`IntegrationTest`(API 통합), `TestTokens`(시험용 로그인 토큰) |
| `dev/` | 로컬 개발 서버(`./gradlew bootTestRun`): 내장 DB·가짜 로그인·가짜 AI, OpenAPI 내보내기 |
| `flow/RequestToPreviewFlowTest.java` | 한 줄 요청 → 되묻기 → 미리보기 → 문장 고치기·카드 사진 바꾸기·버전까지 전체 흐름, 광고 옵션, 예전 광고의 태그 8개 편집·내려받기 제한·직접 입력 초과 거절 |
| `publishing/adapter/out/instagram/InstagramClientTest.java` | 로컬 가짜 서버로 카드별 대체 텍스트 전송·빈 값 생략·1,000자 제한을 확인 |
| `publishing/application/PublishTextTest.java` | 기존 광고의 해시태그 5개 제한·광고 표시·2,200자 줄이기, 카드 대체 텍스트 순서·빈 값·1,000자 줄이기 (외부 호출 없음) |
| `ad/ · publishing/ · platform/ · account/ · catalog/` | 각 패키지 테스트 (패키지 README의 '테스트' 참고). `ad/application/content/ContentCoverOptionsTest`: 표지 안 바꾸기·목록 유지. `ad/application/paint/CardMakerTest`: AI 카드 디자인 → 고치기 → 기본 틀로 돌아가기. `ad/adapter/out/render/PhotoStyleTest`: 사진 글 모양 선택·적용 범위 (크로미움 불필요) |
| `ad/domain/render/RenderValuesTest.java` | 값 객체로 옮기기 전 색·밝은 톤·시드별 글 모양·사진 유무별 배치를 고정값과 비교 (크로미움 불필요) |
| `ad/adapter/out/ai/PromptAssemblerTest.java` | 한 제품·여러 제품·주제·화장품 입력의 모든 단계 호출을 분리 전 기준 파일과 비교. 문자열·호출 설정·이미지 바이트 보존 확인 |
| `notification/` | `application/NotifyFlowTest` 기기·알림 흐름, `application/PushNotificationsTest` 문구·data, `adapter/out/fcm/FcmSenderTest` 가짜 HTTP 전송 |
| 따로 도는 테스트 (태그) | `render`: `CardRendererTest`·`CardDesignRenderTest`·`page/.../DetailRenderTest` (실제 크로미움) · `live`: `LiveEngineTest`(같은 브리프 3회) · `openapi`: `dev/OpenApiExportTest`(`npm run gen:api`가 부름) |
| `flow/PageFlowTest.java` | 블로그 글·상세페이지 API를 가짜 AI·가짜 렌더러로 끝까지: 요청 → 작업 → 조회 → 블록 고치기(검수 다시·suggest) → 내보내기(통과·409) → 삭제, 실패 뒤 다시 만들기, 다른 사용자 404 |
| `page/` | `domain/`(숫자 읽기·사실 잠금·규칙 검수·구역 정리·내보내기), `application/MakePageTest`(가짜 포트로 제작 흐름), `adapter/out/render/DetailHtmlTest`(HTML·자를 자리)·`DetailRenderTest`(render 태그, 실제 크로미움) |
| `architecture/ArchitectureTest.java` | 여섯 업무 모듈의 내부 접근 금지를 포함한 클린 아키텍처 규칙 A1~A8 ([architecture.md](../../../../../../docs/design/architecture.md) 4장, ArchUnit). 얼림 없이 위반은 바로 실패. 최상위 패키지는 8개 모듈(page 포함)만 허용하고, page는 ad·shared만 알고 다른 모듈은 page를 모르며, PublicFileController만 기술 엔드포인트 예외로 둔다. |
| `platform/common/UserScopeGuardTest.java` | JdbcClient 직접 사용을 패키지가 포함된 경로 5개만 허용. 같은 이름의 다른 패키지는 거절 |
| `architecture/ModuleCycleTest.java` | A5 모듈 사이 순환: slices().should().beFreeOfCycles()로 예외 없이 검사 |
| `flow/ErrorContractTest.java` | OpenAPI에 안 나오는 오류 계약 고정: 카드 다시 쓰기 실패 422(problems·빈 warnings), AI 장애 503, 없는 결과물 404, 잘못된 카드 400 |
| `flow/SubjectFlowTest.java` | 여러 제품·주제 제작 API를 가짜 AI·렌더러로 끝까지 검사한다. 제품 간 특징·사진 혼동, 소유권, 편집·다시 쓰기·재생성·복원을 포함한다. |

## 실행

```bash
./gradlew test                                   # 기본
./gradlew test -Prender                          # + 실제 크로미움 렌더링 (build/render-out)
./gradlew test -Plive --tests '*LiveEngineTest'  # 실제 AI, 비용 발생. 모델은 LLM_PROVIDER·LLM_MODEL로 고른다
```

## 규칙·주의

- 개발 서버를 작업 폴더에서 함께 띄울 때는 `--adcheck.dev.database-dir=data/pg-preview --adcheck.dev.database-port=54330`으로 DB를 분리한다. 기본은 기존 `data/pg`·54329이고, 웹·백엔드 포트도 따로 정한다 (`dev/DevConfig.java`).
- 실제 광고에서 발견한 문제는 그 상황을 재현하는 테스트를 먼저 만들고 고친다 (테스트 주석에 '실제 광고에서 발견')
- 테스트는 이 컴퓨터의 `backend/.env`·`local.properties`(실제 Supabase·AI 키)를 쓰지 않는다: `src/test/resources/application-test.yml`에서 덮고 `platform/config/TestSettingsTest`가 확인한다
- `support/DemoLlmClient`는 제품별 사실 번호와 주제 카드도 읽는다. 실제 품질 평가용이 아닌 흐름 검사용 가짜 AI다.

- 교차 수정 회귀 검사: `SubjectFlowTest`의 단일 요청 브리프 일치·사진 허용 카드, `ContentCoverOptionsTest`의 선택 후 문장 편집·잘못된 번호, `CopyEngineTest`의 핵심 사실·없는 사실·기존 문제 보존.

- `flow/RequestToPreviewFlowTest`는 장르별 근거 목록(앱 전용 첫 항목)과 제품 목록의 장르도 확인한다.

- `ad/domain/check/StyleRulesTest`: 실제 광고의 상투어·권유·끝맺음 반복과 경계값. `CopyEngineTest`: 말투 한 번 고치기·실패 시 원문 유지·다시 쓰기는 막지 않음. `flow/RequestToPreviewFlowTest`: 경고 확인 후 저장. `support/Samples`·`DemoLlmClient`의 정상 예시는 상투어 없이 유지한다.

광고 값·규칙 테스트는 본 코드와 같은 `ad/domain/` 아래에 둔다. 엔진 테스트(`CopyEngineTest`·`LiveEngineTest`)는 `ad/application/write/`에 둔다. 테스트 전용 `architecture/`·`flow/`·`dev/`·`support/`는 그대로 둔다. `flow/SubjectFlowTest`는 CatalogReader로 광고 재료를 읽어 제품별 사실 검사를 확인한다. `support/Samples`는 광고용 AdBrand·AdProduct·AdFact·AdContext를 만들고, `sheet()`는 같은 견본을 글 모듈용 `ProductSheet`로 바꾼다.

- `platform/ai/ChatLlmClientTest`·`LlmJsonTest`: AI 공급자 요청·예비 모델 전환과 JSON 읽기. `ChatLlmClientTest`는 내부의 가짜 모델 배정으로 실제 AI 테스트 없이 돈다.

- `catalog/adapter/out/ai/FactSuggesterTest`·`web/SalesPageTest`: 장점 후보 근거 검사·판매 페이지 추출. `platform/image/ImageShrinkTest`: 공용 사진 줄이기.

- `ad/application/content/EditCopyTest`: sealed 편집 결과의 거절·확인·경고 수락과 저장 여부. `ad/adapter/in/web/RequestStageTest`: 진행 단계 응답 호환.

- `ad/application/content/ConsistencyTest`: 동시 등록의 하루 한도·중복 재생성·DB 유일 인덱스, 동시 편집의 서로 다른 버전, 검수 저장 실패의 결과물 되돌림, 작업 등록 실패의 게시 기록·작업 되돌림과 재시도 (6개, 내장 DB·가짜 이미지·외부 호출 없음).
  - 저장 실패는 실제 저장소로 호출을 넘기는 일반 목 객체에서 설정한다. Spring 프록시 빈을 스파이로 감싸지 않는다.

- `ad/domain/DomainRulesTest`: 제작 대상 경계·오류 문구·사실 번호 조립·편집 규칙을 도메인에서 확인한다 (8개).

`architecture/`의 `ObjectDesignTest`는 종류 상수의 접근 위치와 전체 경로 대신 import 사용을 검사한다. `ad/domain/brief/BriefAssemblyTest`는 새 요청 브리프의 경계값·오류 문구를 확인한다.

## AI 사용량

`AiUsageRecordingTest.java`는 BRIEF·FACTS·제작 성공/실패의 누락·중복을, `AiUsageParsingTest.java`는 잘못된 JSON의 사용량 보존·예전 JSON 호환을 확인한다. `AiUsageApiTest.java`는 실제 내장 DB 저장·API 사용자 분리·날짜·편집 구분을 확인한다.

혼합형 시험: `ad/domain/MixedFlowTest`·`ad/adapter/out/render/MixedCardHtmlTest`·`catalog/application/ReviewFinderTest`. `ad/application/paint/CardMakerTest`는 혼합형 AI 디자인 호출 0회를 확인한다. `support/DemoLlmClient`는 REVIEWS에 빈 후보로 답한다. LiveEngineTest·ChatLlmClientTest의 모델 표에도 새 단계가 포함된다.

`DemoLlmClient`: 사진만 구성의 캡션 전용 요청(카드 틀 규격 칸이 없는 카피 요청)에는 캡션·해시태그만 답한다.

판매 페이지 상세 후보: `catalog/adapter/out/web/PageSpecsTest`·`PageBodyTest`·`SalesPageBrowserTest`(render), `catalog/application/SpecFinderTest`, `catalog/adapter/out/ai/SpecSuggesterTest`, `catalog/adapter/in/web/SpecSuggestionsApiTest`. `support/DemoLlmClient`는 SPECS에 빈 lines로 답한다. ChatLlmClientTest·LiveEngineTest 모델 표에도 SPECS가 있다.

`support/Samples.java`의 기본 제품 소개 예시는 본문을 해요체로 맞추고 구매 안내에서 확인 행동을 권한다.

`application/InstagramFlowTest`는 사실을 충분히 등록한 8장 캐러셀 게시와, 문구 품질 안내가 있는 결과의 자동 게시·일반 지식 미확인 차단을 확인한다.

`support/Samples.java`는 품질 검사를 통과하는 공용 문안을 제공한다. 표지 부제는 장점의 사실 구를 미리 쓰지 않고, 구매 안내 본문은 자동 표시되는 브랜드·제품명을 반복하지 않는다.

`support/Samples.java`의 `createBrief`는 테스트용 짧은 브리프 생성 도우미다. 생략한 값은 정식 생성자에 기본값으로 넘기며 실제 도메인에는 테스트 전용 생성자를 두지 않는다.

`AiUsageRecordingTest.java`는 공통 `CardImages.renderInput`을 실제 메서드로 조립하면서 제작 성공·실패의 사용량 기록을 확인한다.

`support/DemoPageAi.java`: 블로그 글·상세페이지(page 모듈)용 가짜 AI. `DemoLlmClient`가 사용자 글 첫 줄(`# 페이지 작업: …`)을 보고 넘긴다. 지시문 속 사실 목록으로 구역·블록·사실 번호가 든 JSON을 만들어 쓰기·고치기·의미 검수에 답하므로 키 없이(`bootTestRun` 포함) 전체 흐름이 돈다.

`ad/domain/MixedClientParityTest`는 웹 상수만 대조한다. 이 저장소에는 앱(`mobile/`) 폴더가 없어 앱 대조 사례를 뺐다.

## 내 저장소 흐름 (docs/store-flow.md)

- `flow/StoreFlowTest.java`: 가짜 AI로 문서 올리기 → 작업 → 확정 대기 → 확정(409) → 새 값으로 바꾸기 → 이전 값이 든 글 검수 실패 → 되돌리기, 문서 삭제 시 사실 삭제, 고른 사실·필수 고지로 글 만들기, 받은 글 검수, 출처 저장, 다른 사용자 404.
- `catalog/domain/FactClashesTest`·`BrandFactTest`·`DocumentFactsTest`, `catalog/application/ReviseFactsTest`, `catalog/adapter/out/document/OfficeDocumentReaderTest`, `page/domain/TextReviewTest`.
- `support/DemoDocumentAi.java`: 문서에서 사실 뽑기용 가짜 AI. `DemoLlmClient`가 사용자 글 첫 줄(`# 문서 작업: FACTS`)을 보고 넘긴다. 쪽마다 숫자가 든 문장을 문서에 적힌 그대로 인용하고, 검증이 버리는 것도 보이게 문서에 없는 후보를 하나 섞는다. 키 없이(`bootTestRun` 포함) 문서 흐름이 돈다.
- 숫자 읽기 테스트는 본 코드를 따라 `shared/domain/number/KoreanNumbersTest`로 옮겼다.
