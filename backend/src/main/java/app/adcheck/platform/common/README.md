# platform/common — 사용자 분리·오류

모든 기능이 쓰는 기본 도구. 가장 중요한 것은 **사용자 분리**: 서버는 DB에 서버 권한으로 붙어서 RLS가 자동으로 적용되지 않으므로, 모든 조회에 사용자 조건을 코드에서 강제한다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `UserScopedJdbc.java` | 사용자 분리 공통 계층. SQL에 `user_id = :userId` 조건이 없으면 실행하지 않는다 |
| `ApiErrors.java` | `shared/domain/error`의 예외를 400·404·409 한국어 ProblemDetail로 변환. multipart 용량 초과는 413과 한 장 15MB 안내, 나머지 multipart 오류는 400 안내 |
| `SystemValues.java` | shared의 Clock·IdGenerator 구현. 실제 시각과 UUID 생성 |
| `Json.java` | jsonb 컬럼 읽기·쓰기 |

## 규칙·주의

- 사용자 데이터 테이블은 반드시 `UserScopedJdbc`로 읽고 쓴다 (`JdbcClient` 직접 사용 금지)
- 남의 데이터는 403이 아니라 404로 답한다 (있는지도 알려주지 않기)
- 오류 메시지는 사용자가 읽는 한국어 문장으로 쓴다

## 테스트

- `UserScopeGuardTest` 조건 없는 SQL을 막는지
- `UserIsolationTest` 두 계정이 서로의 브랜드·제품을 못 보는지

`SpringUnitOfWork.java`: UnitOfWork를 TransactionTemplate과 PostgreSQL 트랜잭션 잠금으로 구현한다. 사용자 ID와 범위로 잠금 키를 만들고, 끝나면 잠금을 푼다. AI·파일 저장은 호출 전에 마친다.

`ApiErrors.java`: 너무 큰 올리기(413)의 안내는 올린 주소로 가린다. `/documents`로 끝나면 "문서가 너무 커요. 30MB까지", 그 밖은 사진 안내(15MB)다.
