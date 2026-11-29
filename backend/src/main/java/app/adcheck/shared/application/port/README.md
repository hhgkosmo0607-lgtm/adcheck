# shared/application/port

JobScheduler는 작업 종류와 값 목록을 받아 등록한다. JSON 저장 형식은 platform이 맡는다.

| 파일 | 역할 |
| --- | --- |
| `JobScheduler.java` | 작업 등록 포트 |

| `JobReader.java` | 최근 작업 상태·진행 단계·오류, 오늘 등록 수 |
| `Clock.java` | 제작에 걸린 시간 측정 |
| `IdGenerator.java` | 새 결과물 ID 생성 |
| `UnitOfWork.java` | 사용자·범위별 잠금과 짧은 DB 트랜잭션. 실패하면 함께 되돌림 |
| `OutputCredits.java` | 결과물 제작 크레딧: 1개 쓰고 작업 등록(`spend`), 실패한 작업에 쓴 것 돌려주기(`refund`). 구현은 account의 `MonthlyCredits` ([docs/credits.md](../../../../../../../../docs/credits.md)) |

구현은 platform의 QueueJobReader·SystemValues·SpringUnitOfWork가 맡는다. 업무 모듈이나 저장 형식을 참조하지 않는다.

## AI 사용량

`AiUsageStore.java`는 사용자별 AI 사용량 저장·편집 저장·날짜 조회 포트다. 사용량을 받은 유스케이스가 성공 또는 실패를 한 번만 기록한다.

`DeletedFiles.java`: DB 삭제 후 폴더 목록을 정리하는 포트. 파일 삭제 실패는 기록하고 다음 폴더 정리를 계속한다.
