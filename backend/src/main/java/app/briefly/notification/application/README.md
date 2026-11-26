# application

`PushNotifications.java`: AdNotifier 구현과 게시 알림. `DeviceRegistry.java`: 기기 등록·해제. [port](port)의 계약만 쓰며 스프링 없이 config에서 조립한다. NotifyFlowTest·PushNotificationsTest로 확인한다.

PushNotifications는 광고의 AdNotifier와 게시의 PostNotifier를 함께 구현한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.
