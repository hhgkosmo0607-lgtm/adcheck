# shared — 함께 쓰는 값

모듈 사이에서 함께 쓰는 값과 실패 계약. 업무 모듈이나 platform을 참조하지 않는다.

| 폴더 | 하는 일 |
| --- | --- |
| [`domain/`](domain) | 사용자 ID·작업 상태·재시도 실패 계약, 업무 오류, AI 단계·사용량 |

## 규칙·테스트

- 자바 표준만 쓴다. 스프링·JDBC·JSON 라이브러리는 금지한다.
- `architecture/ArchitectureTest`의 A1·A8로 의존 방향을 검사한다.

[application/port/JobScheduler](application/port)는 작업 등록 계약이며, platform이 구현한다. 작업 종류는 domain의 JobKind다.
