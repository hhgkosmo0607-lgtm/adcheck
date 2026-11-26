# web — 광고 HTTP API

| 파일 | 역할 |
| --- | --- |
| `RequestController.java` | 요청 생성·되묻기·재생성·삭제(`DELETE /api/requests/{id}`, 성공 204·남의 것 404·진행 중 409), AdQueries의 목록·상세·버전을 화면 응답과 서명 URL로 조립. 일반 지식 목록과 총비용은 `CopyResult.knowledge`·`Content.totalCostUsd`에서 받음 |
| `RequestViews.java` | RequestView·ContentView·RequestSummary·VersionSummary와 카드·사진·지식 문장 응답. `ContentView.notices`는 코드가 정리한 곳(자동으로 고친 곳·뺀 카드·확인이 필요한 곳) |
| `ContentController.java` | 편집·다시 쓰기·사진 선택/교체·복원·지식 확인·ZIP 다운로드, sealed 편집 결과와 예외를 기존 HTTP 오류로 변환. 문제 목록은 ProblemJson으로 기존 규칙 이름 문자열을 유지 |
| `GenreController.java` | 장르 목록과 지원 여부 |

클래스·메서드·record 이름, request-controller·content-controller·genre-controller 태그와 operationId를 유지한다. 직접 DB 어댑터를 부르지 않는다. ZIP 파일 읽기와 서명 URL은 웹에서 처리한다.

## 테스트

RequestStageTest: 알려진 단계는 그대로, 누락·모르는 단계는 null. 응답 세 값의 OpenAPI 속성을 저장된 규격과 대조하고 장수 조절 내부 값이 응답에서 빠지는지 확인한다.
RequestToPreviewFlowTest·SubjectFlowTest·ErrorContractTest: 성공 응답과 400·404·409·422·503 계약.

`RequestController.CreateRequest`의 기존 look에 선택적 creativeChoice를 받는다. 예전 요청은 선택 없이 동작하고 새 선택의 버전·특징·사진 조건은 도메인/유스케이스에서 확인한다. 사진이 없거나 사용 장면이 부족하면400으로 안내한다. 별도 AI 호출 API는 추가하지 않았다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

## 방향별 흐름과 지시문 v2

`RequestController.java`의 편집 칸 제한은 `AdQueries.specsFor`로 저장된 브리프의 방향·버전에 맞춘다. 응답 필드는 그대로다.

`RequestController.CreateRequest`는 사진만 구성(사진 수로 장수를 정함)의 입력 장수를 비운 뒤 검사한다. 기존 틀의 3~10장 입력 검사는 유지한다. 실제 장수와 2장 이상 사진 조건은 `BriefAssembly`가 정한다.

`RequestStageTest.java`는 사진만 구성의 입력 장수 정리와 기존 틀의 입력 보존을 확인한다.

혼합형 요청은 입력 장수를 그대로 넘기고, `BriefAssembly`가 자료가 허락하는 범위(3장~자동 장수)인지 검사한다. 비우면 자동 장수. `look.extras`의 자료 형식은 기존 creativeChoice 자료와 같다.

요청 조회의 `RequestViews.BriefView`는 기존 `BriefDraft` 응답 필드(`mixedLayout`·`complete` 포함)를 유지하고 내부 장수 조절 값은 내보내지 않는다. `ReviewView`는 검수 지적을 `ProblemJson`으로 바꾼다. OpenAPI의 이름은 BriefDraft·ReviewRound·Problem 그대로다. 화면은 `omitted`의 역할·이유로 빠진 카드를 안내할 수 있다.
