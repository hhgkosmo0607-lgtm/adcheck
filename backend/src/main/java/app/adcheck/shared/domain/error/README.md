# shared/domain/error — 공통 업무 오류

| 파일 | 역할 |
| --- | --- |
| `BadRequestException.java` | 잘못된 입력 |
| `NotFoundException.java` | 없거나 다른 사용자의 것. 둘을 구분하지 않는다 |
| `ConflictException.java` | 지금 상태에서는 할 수 없는 요청 |

순수 `RuntimeException`만 쓴다. 스프링 애너테이션은 두지 않는다. HTTP 상태·ProblemDetail 변환은 `platform/common/ApiErrors`가 맡는다.

테스트: `flow/ErrorContractTest`와 사용자 분리 API 테스트.
