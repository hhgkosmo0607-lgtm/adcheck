# account/adapter/in/web — HTTP 입력

컨트롤러·메서드·record 이름과 응답 모양을 유지한다.

| 파일 | 역할 |
| --- | --- |
| `AiConnectionController.java` | AI 연결 조회·시작·해제와 공개 콜백. 키 원문 없이 상태·끝 네 자리만 반환. 웹 /account/ai 또는 설정된 앱 주소로 복귀 |
| `MeController.java` | 내 정보 조회와 confirm 확인 후 계정 삭제. 성공하면 204 |
| `ConsentController.java` | 동의 상태 조회, 필수 항목 검사 후 동의 이력 저장 |

## 테스트

ConsentTest·AccountDeletionTest로 HTTP 흐름 확인.

## AI 사용량

`AiUsageController.java`는 `GET /api/me/ai-usage`로 본인의 사용량만 조회한다. 선택 날짜 from/to는 UTC, 양 끝 날짜 포함이며 역순은 거절한다.
