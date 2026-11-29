# notification — 폰 알림

기기를 등록하고 광고 완성·실패·인스타 게시 완료·실패를 사용자의 기기 전부에 알린다.

| 계층 | 파일·역할 |
| --- | --- |
| [domain](domain) | Notice(문구·data), DevicePlatform(IOS·ANDROID) |
| [application](application) | PushNotifications(광고·게시 알림), DeviceRegistry(기기 등록·해제) |
| [application/port](application/port) | DeviceStore(기기 저장), PushSender(전송) |
| [adapter/in/web](adapter/in/web) | DeviceController(기기 API) |
| [adapter/out/persistence](adapter/out/persistence) | JdbcDeviceStore(UserScopedJdbc) |
| [adapter/out/fcm](adapter/out/fcm) | FcmSender(FCM HTTP v1) |
| [config](config) | NotificationConfig(유스케이스 조립) |

## 규칙

- domain·application은 스프링·JDBC·JSON을 쓰지 않는다. 유스케이스는 config의 Bean으로만 만든다.
- `/api/devices`·`/api/devices/unregister`의 요청·검증·이름을 유지한다.
- `adcheck.push.firebase-service-account`(FIREBASE_SERVICE_ACCOUNT)가 없거나 잘못되면 알림만 끈다. 비밀값은 코드·로그에 남기지 않는다.
- 저장 → 자동 게시 → 알림 → 작업 완료 순서를 유지한다. 알림 오류는 기록만 하고 넘긴다.
- FCM 404 또는 registration token 오류인 400만 무효 토큰으로 보고 지운다.
- 같은 기기의 계정 이동, 로그아웃 해제, 계정 삭제 시 연쇄 삭제를 유지한다.
- 연결 5초·응답 10초 제한과 접근 토큰 재사용을 유지한다.

## 테스트

- `application/NotifyFlowTest`: 등록·계정 이동·해제·광고 알림·무효 토큰·계정 삭제·알림 꺼짐.
- `application/PushNotificationsTest`: 4종 문구·자동 게시 문구·data·requestId 생략.
- `adapter/out/fcm/FcmSenderTest`: JWT 서명·접근 토큰 재사용·전송 모양·무효 토큰·설정 형식·알림 꺼짐. 가짜 HTTP만 쓴다.
- `publishing/application/InstagramFlowTest`: 게시 완료·실패 알림.
- `./gradlew test --offline`: 전체 흐름과 아키텍처 규칙 검사.

PushNotifications는 publishing의 PostNotifier(게시 완료·실패 알림)도 구현한다. 의존 방향은 notification → publishing이다.
