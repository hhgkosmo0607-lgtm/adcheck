# job — 제작 작업 입력

`GenerateJob.java`: JobHandler 구현. GenerateAd를 부르고 진행 상태를 JobQueue에 알린다. 완성 결과와 실패의 사용량·검수 기록을 기존 JSON으로 돌려준다. 엔진 실패의 사용자 문구는 `EngineFailure`의 쉬운 말 그대로이고, 내부 검사 문구는 작업 기록(detail)의 `problems`에만 남긴다. 최종 실패 때만 adFailed를 알린다. 작업 완료 처리는 기존 JobWorker가 맡는다.

## 테스트

RequestToPreviewFlowTest·SubjectFlowTest·NotifyFlowTest·JobWorkerTest로 작업 완료·실패·알림을 확인한다.
