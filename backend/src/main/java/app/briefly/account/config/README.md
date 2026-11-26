# account/config — 조립

기술 구현을 계정 포트에 연결한다.

| 파일 | 역할 |
| --- | --- |
| `AccountConfig.java` | CurrentUserResolver·FileStorage를 포트에 연결하고 DeleteAccount 빈 생성 |

`AiConnections`는 AiConnectionStore·AiOAuthStates·OpenRouterOAuth 포트로 조립한다.
