# platform/health — 상태 확인

배포한 곳(컨테이너 업체)의 상태 확인이 부르는 주소. 순서·설정은 [docs/deploy.md](../../../../../../../../docs/deploy.md).

| 파일 | 역할 |
| --- | --- |
| `HealthController.java` | `GET /api/public/health`. 로그인 없이 열린다. 연결 얻기까지 합쳐 3초 안에 DB가 확인되면 200 `{"status":"ok"}`, 아니면 503 `{"status":"unavailable"}`. 연결 풀이 다 차도 오래 기다리지 않는다. 확인이 겹치면 DB에는 하나만 묻고 나머지는 그 결과를 기다린다 |

## 규칙·주의

- 버전·주소·오류 내용 같은 안쪽 정보는 응답에도 로그에도 넣지 않는다 (로그에는 오류 종류 이름만)
- 업무 컨트롤러가 아니라 아키텍처 테스트(A7)에서 `PublicFileController`처럼 예외로 둔다

## 테스트

- `platform/health/HealthApiTest`: 로그인 없이 200, 응답은 상태 한 낱말
- `platform/health/HealthControllerTest`: DB에 닿지 않으면 503, 오류 내용이 응답에 섞이지 않음, 연결 풀이 막혀도 한도 안에 503, 요청 20개가 겹쳐도 DB에는 한 번만 묻기
