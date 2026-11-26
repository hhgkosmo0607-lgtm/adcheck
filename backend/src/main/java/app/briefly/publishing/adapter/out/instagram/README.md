# publishing/adapter/out/instagram

인스타 그래프 API를 부르는 곳. 포트 `InstagramGateway`를 구현하고, 인스타 JSON·HTTP 오류를 포트의 값과 오류(`InstagramException.Kind`)로 바꾼다. 설정은 `INSTAGRAM_*`(`briefly.instagram.*`) 그대로.

| 파일 | 역할 |
| --- | --- |
| `InstagramClient.java` | 로그인 주소·토큰 교환·장기 토큰·내 계정, 캐러셀 게시(카드별 조각 → 묶음 → 처리 확인 → 게시), 게시물 주소, 최근 게시물 찾기(`findRecentPost`: 같은 캡션이 방금 올라갔는지). 오류 분류: 만료(190)·권한(10·200)·활동 제한(subcode 2207051, 한도보다 먼저 가려냄)·한도(9·4·2207042)·앱 차단 |

## 테스트

- `publishing/adapter/out/instagram/InstagramClientTest` (로컬 가짜 서버): 카드별 대체 텍스트, 활동 제한을 한도로 착각하지 않음, 최근 게시물 찾기(시각 형식 `+0000`)

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.
