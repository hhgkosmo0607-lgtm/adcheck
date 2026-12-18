# platform/job — 작업 대기열

오래 걸리는 일(광고 제작, 인스타 게시)을 PostgreSQL 작업 테이블에 넣고 하나씩 꺼내 처리한다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `JobQueue.java` | 등록·가져가기(`FOR UPDATE SKIP LOCKED`로 같은 작업 두 번 처리 방지)·완료·실패·미루기, 진행 단계 기록 |
| `JobWorker.java` | 주기적으로 작업을 꺼내 작업 사용자로 AiCaller 범위를 열고 종류별 처리기에 넘김, 서버가 죽어 멈춘 작업 복구, 일시 오류 재시도. 종료 신호(컨텍스트 닫기 시작)를 받으면 하던 작업만 마치고 새 작업·회수를 하지 않는다. 가져오는 사이에 종료가 시작되면 그 작업은 돌리지 않고 `JobQueue.release`로 되돌린다 |
| `JobHandler.java` | 작업 종류별 처리기 인터페이스 (`ad/adapter/in/job/GenerateJob`, `publishing/adapter/in/job/PublishJob`, `page/adapter/in/job/PageJob`) |
| `Job.java` | 작업 한 건. 상태는 `shared.domain.JobStatus`, 진행 단계는 처리기가 알린 문자열 |
| `DeferJob.java` | 지금은 안 되지만 나중엔 되는 작업 (인스타 게시 한도 → 1시간 뒤) |
| `PermanentJobFailure.java` | 다시 해도 같은 결과인 실패 (재시도 안 함) |

## 흐름

등록(QUEUED) → 가져감(RUNNING, locked_at, owner) → 처리기 실행(도는 동안 1분마다 생존 신호) → 완료(DONE) / 일시 오류면 다시 QUEUED(시도 횟수 +1) / 영구 실패면 FAILED → 실패 뒤처리(onFailed, failure_handled_at)

## 서버 여러 대 (V37)

- 가져갈 때 이 서버의 번호를 `jobs.owner`에 적는다. 완료·실패·다시 시도·미루기·되돌리기·진행 기록은 주인이 같고 `RUNNING`일 때만 바꾸고, 바꿨는지 true/false로 돌려준다. 다른 서버가 회수해 간 작업을 늦게 끝내면 아무것도 적지 않는다 (환급·onFailed도 하지 않는다).
- 생존 신호는 작업이 도는 동안 따로(가상 스레드) `JobQueue.heartbeat`로 1분마다 보낸다. 스프링 스케줄러는 스레드 하나라 작업을 도는 동안 다른 일정이 돌지 못한다. 5분(`STALE_AFTER`) 끊기면 `takeStale`이 주인을 바꿔 가져간다.
- 실패 뒤처리는 `markFailureHandled`(조건부 UPDATE)와 처리기의 `onFailed`를 한 트랜잭션으로 해 한 번만 남긴다. 실패를 적은 뒤 꺼지면 `recover`가 1분 넘게 남은 것을 마저 한다 (`failedUnhandled`).
- `recover`는 실패했는데 못 돌려준 크레딧과, AI 전에 잡아 뒀다가 기한(30분)이 지난 크레딧(`expiredCreditHolds`)도 돌려준다. 같은 번호는 한 번만 돌려준다.

## 규칙·주의

- 작업이 실패로 끝나는 모든 길(영구 실패, 재시도 소진, 메모리 초과, 멈춘 작업)에서 `shared`의 `OutputCredits.refund`로 그 작업에 쓴 제작 크레딧을 돌려준다. 크레딧을 쓰지 않은 작업이면 아무 일도 없다. 다시 시도하는 동안에는 돌려주지 않는다

- `contract`·`engine`을 참조하지 않는다. `shared.domain.RetryableFailure`로 재시도 여부와 최종 실패 문구를 받는다
- 처리기는 같은 작업을 다시 받아도 안전하게 만든다 (서버 재시작 후 복구될 수 있음)
- 게시 작업은 멈췄다고 다시 돌리지 않는다 (이미 올라갔을 수 있음 → 실패 처리 후 사용자 확인)

## 테스트

- `JobQueueTest`: 동시 가져가기·모르는 진행 단계 문자열 보존·회수된 뒤 늦게 끝난 서버는 덮어쓰지 않음·끝난 작업은 회수 안 됨·긴 작업도 생존 신호로 지킴
- `flow/CreditFlowTest`: 실패 뒤처리 전에 꺼진 글을 recover가 실패로 끝냄, 잡아 둔 크레딧 돌려주기
- `JobWorkerShutdownTest`: 종료가 시작되면 새 작업을 가져가지 않고, 하던 작업은 마치고, 가져오는 중에 종료되면 되돌린다
- `JobWorkerTest`: AI 오류 종류별 재시도·횟수 제한·실패 문구·다른 모듈의 실패 계약·작업별 사용자 문맥 분리
- `InstagramFlowTest` (멈춘 게시·제작 작업 복구)

`QueueJobScheduler.java`: shared의 JobScheduler를 구현하고 값 목록을 기존 JSON payload로 바꾼다. 작업 종류는 shared.domain.JobKind, 게시 처리기는 publishing/adapter/in/job/PublishJob이다.

`QueueJobReader.java`: shared의 JobReader 구현. 사용자별 작업을 Snapshot으로 읽는다. QueueJobScheduler는 payload가 null이면 기존처럼 빈 JSON 객체로 등록한다.

V16의 `jobs_one_active_generate` 부분 유일 인덱스로 같은 요청의 대기·실행 중 제작 작업 중복을 막는다. JobQueue는 이 인덱스 위반만 기존 ConflictException("이미 만들고 있습니다")으로 바꾼다. ConsistencyTest로 중복 거절과 완료 뒤 재등록을 확인한다.

글 제작(`JobKind.PAGE`) 작업은 `request_id` 없이 등록하고 payload의 `pageId`로 글을 가리킨다. 같은 글의 중복 제작은 글 상태(실패한 글만 다시 만들기)로 막는다.

문서에서 사실 뽑기(`JobKind.DOCUMENT`, 처리기 `catalog/adapter/in/job/DocumentJob`)도 `request_id` 없이 등록하고 payload의 `documentId`로 문서를 가리킨다.
