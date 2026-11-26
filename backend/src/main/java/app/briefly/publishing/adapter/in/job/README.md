# publishing/adapter/in/job

PublishJob이 작업 payload를 읽고 진행 단계를 기록한다. 결과값을 DeferJob·PermanentJobFailure로 바꾼다. 실패 알림은 기존 onFailed 순서대로 보낸다.

| 파일 | 역할 |
| --- | --- |
| `PublishJob.java` | PublishJob이 작업 payload를 읽고 진행 단계를 기록한다. 결과값을 DeferJob·PermanentJobFailure로 바꾼다. 실패 알림은 기존 onFailed 순서대로 보낸다. |

