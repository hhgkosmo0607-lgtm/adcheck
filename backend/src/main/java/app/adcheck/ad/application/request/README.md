# request — 광고 요청

| 파일 | 역할 |
| --- | --- |
| `CreateAd.java` | 제품·여러 제품·주제 요청의 조회·BriefAssembly 검사/조립·추출·카탈로그 쓰기·저장·제출 흐름 |
| `AnswerQuestions.java` | 되묻기 답과 근거 반영, 완성하면 작업 등록 |
| `Regenerate.java` | 제작 중인지 확인한 뒤 같은 브리프로 다시 등록 |
| `SubmitAd.java` | 하루 생성 한도 확인 → 제작 크레딧 1개 쓰고 작업 등록(없으면 409) → 요청 상태 갱신 |

CatalogReader·CatalogWriter·AdRequestStore·shared의 JobReader·JobScheduler를 쓴다. 장수 계산은 domain/CardCount가 맡는다. NewAd는 유스케이스 입력이며 HTTP 요청 record는 웹 어댑터에 둔다.

## 테스트

RequestToPreviewFlowTest·SubjectFlowTest: 기존 요청·되묻기·재생성·한도와 제품별 재료 흐름을 확인한다. 기대값은 그대로다.

SubmitAd는 UnitOfWork의 사용자별 `generate` 잠금 안에서 진행 중 작업·하루 한도 확인과 등록을 묶는다. 처음 제출할 때 요청 상태 갱신도 함께 되돌린다. Regenerate는 제출 상태를 확인하고 중복 검사는 SubmitAd에 맡긴다. ConsistencyTest로 동시 요청의 한도·재생성 중복을 확인한다.

`CreateAd`가 부르는 도메인 `BriefAssembly`는 예시 선택의 사진 필요 조건을 확인한다. 생활 장면형은 SCENE 사진이 필요하다. 앱 예시는 기존 캡처 전용 구성을 사용하도록 안내한다. 선택은 기존 Look JSON에 광고별로 저장되어 재생성에도 유지된다.

비교·후기·혜택 자료는 `CreativeMaterials.applyForNew`에서 제품·혜택 종료일을 대조한 뒤 요청을 저장한다. 비교는 제품마다 근거 있는 특징, 후기·혜택은 해당 제품 하나가 필요하다. `BriefAssembly.validateCreative`의 자료 검사를 통과하기 전에 AI를 호출하거나 제품 기본값을 바꾸지 않는다.

`CreateAd`는 주입받은 `Clock.millis()`를 한국 날짜(`Asia/Seoul`)로 바꿔 `BriefAssembly.validateCreative`·`productDraft`·`subjectDraft`와 `BriefResolver.resolve`에 넘긴다. 혜택 종료일 등 날짜가 필요한 규칙은 도메인이 전달받은 날짜로 검사한다. `AnswerQuestions`는 한국 기준 시스템 날짜를 읽어 `BriefResolver.resolve`에 넘긴다.

브리프 계산·검사는 `BriefAssembly`에 있다. 조립·추출·resolve가 끝난 뒤에만 카탈로그에 쓴다. 성공한 제품·주제 경로 모두 마지막에 `touchBrand`로 브랜드 최근 사용 시각을 남긴다(브랜드 목록 정렬). 거절된 장수·특징·사진 요청은 타깃·꾸밈·장르·사용 시각을 저장하지 않는다. 성공한 제품 경로의 `setTarget` → `rememberLook` → `setGenre` → 저장 → `touch`, 주제 경로의 저장 → 제품별 `touch` → `rememberLook` 순서와 호출 조건은 그대로다. `rememberLook`에는 resolve 전의 말투·꾸밈을 쓴다.

`AdContext.withProductTarget`으로 요청 타깃을 먼저 사본에 반영한다. AI 입력은 기존 setTarget 뒤 조회와 같고 원본은 바꾸지 않는다. `CreateAdTest`가 거절 시 쓰기 없음·성공 시 입력과 쓰기 값/순서·resolve 전 말투 기억을 확인한다.

## AI 사용량

`CreateAd.java`는 BRIEF 결과와 사용량을 받고 요청 저장 뒤 request_id와 함께 기록한다. 빈 추출 결과도 사용량이 있으면 남긴다.

`DeleteRequest.java`: `RequestDataEraser`의 DB 삭제가 커밋된 뒤 `DeletedFiles`로 모든 결과물 버전의 카드 폴더를 정리한다. 인스타 게시물은 건드리지 않는다.
