# shared/domain — 공통 값과 실패 계약

| 파일 | 역할 |
| --- | --- |
| `PhotoUse.java · TextLayout.java` | 브랜드와 광고가 같이 쓰는 사진 사용·글 배치 옵션. 클래스 이름과 API 모양 유지 |
| `PhotoFocus.java` | catalog·ad가 함께 쓰는 주 피사체 박스(x·y·w·h, 0~1 비율). 사진 밖·넓이 0·유한하지 않은 값을 거절하고 중심 좌표를 계산한다. 시험: `PhotoFocusTest` |
| `PhotoPaths.java` | 저장소 사진 파생 파일 이름 규칙: 누끼본은 원본 경로 뒤 `.cutout.png`. 사진을 그릴 때(ad)와 지울 때(catalog)가 같은 규칙을 쓴다 |
| `ProductSpecs.java` | 제품 상세 정보: 항목·내용 줄(`SpecLine`) 목록. 최대 6줄·항목 20자·내용 40자·빈 값 거절을 생성자에서 검사(`BadRequestException`). catalog의 Product와 ad의 AdProduct·MixedLayout이 같이 쓴다. `hasLines`(isEmpty로 두면 JSON에 empty가 섞임) |
| `UserId.java` | 로그인한 사용자 ID. 모든 사용자 조회에 넘긴다 |
| `JobStatus.java` | 작업 상태 (대기→제작 중→완료→실패). 기존 enum 이름·값 유지 |
| `RetryableFailure.java` | `temporary()`로 재시도 여부, `failureMessage()`로 최종 사용자 문구 전달 |
| [`ai/`](ai) | 공통 AI 단계·호출별 사용량 |
| [`number/`](number) | 숫자 읽기(`NumberReader`·`KoreanNumbers`). page의 글 검수와 catalog의 사실 값 비교가 함께 쓴다 |
| [`wording/`](wording) | 질병·치료 표현 목록(`MedicalWords`). 인스타 검수(ad)·글 검수(page)·사실 후보 거르기(catalog)가 함께 쓴다 |
| `ProductLine.java` | 제품 업종(일반·의류·화장품·식품). 장르→업종은 ad의 `Genre`, 업종→상세페이지 구성은 page의 `PageCategory`가 안다. 상수 이름은 상세페이지 구성 이름과 같다 |
| [`error/`](error) | 프레임워크 없는 공통 업무 오류 |

스프링·JDBC·JSON과 업무 모듈·platform에 의존하지 않는다. 실패의 상세 종류는 구현 쪽에서 판단한다.

테스트: `architecture/ArchitectureTest`, `platform/job/JobWorkerTest`.

`JobKind.java`: 작업 종류 GENERATE·PUBLISH·PAGE(블로그 글·상세페이지 제작)·DOCUMENT(문서에서 사실 뽑기). platform과 업무 모듈이 같은 값을 쓴다.

광고별 꾸밈·예시·자료 값은 [ad/domain/look](../../ad/domain/look)에 둔다. catalog.domain도 쓰는 사진·글 배치 값은 여기에 둔다.

`DeletionPolicy.java`: 광고·브랜드 삭제의 진행 중 판정. 모든 버전의 제작·게시 작업과 게시 기록 중 QUEUED·RUNNING이 하나라도 있으면 409 안내를 만든다. 완료·실패·게시 완료 기록은 삭제할 수 있다.
