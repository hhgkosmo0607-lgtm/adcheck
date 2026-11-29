# job — 글 제작 작업

`PageJob.java`: `JobHandler` 구현(`JobKind.PAGE`). 작업 payload의 `pageId`로 `MakePage`를 부르고 진행 단계를 `JobQueue`에 알린다. 끝내 실패하면 글에 실패 문구를 남긴다. PAGE 작업은 `request_id` 없이 등록된다 (요청 표와 이어지지 않는다). 만드는 사이 글이 지워졌으면 아무것도 하지 않고 끝낸다.

## 테스트

`flow/PageFlowTest`: 작업 완료·실패·다시 만들기.
