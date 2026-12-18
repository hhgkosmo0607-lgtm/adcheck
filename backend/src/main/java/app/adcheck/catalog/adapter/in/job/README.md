# catalog/adapter/in/job — 사진 분석 시작

`PhotoAnalysisWorker.java`는 2초마다 DB의 분석 전 사진을 `PhotoAnalysis`에 넘긴다. 분석 완료를 기다리지 않는다. 종료 신호를 받으면 새 사진을 더 꺼내지 않는다. `PhotoAnalysis.poll`은 실행기에 넘기기 직전에도 한 번 더 본다 (`PhotoAnalysisWorkerTest`, `PhotoAnalysisTest`). 광고의 `platform/job` 큐와 실행기를 공유하지 않는다.

- `adcheck.photo-analysis.enabled`: 자동 분석 여부. 생략하면 `adcheck.worker.enabled`를 따르며 기본은 true.
- `adcheck.photo-analysis.poll-interval`: 조회 간격, 기본 2s.
- `adcheck.photo-analysis.concurrency`: 전용 실행기의 동시 분석 수, 1~2(기본 2).
- 자동 분석을 꺼도 광고 제작 작업은 시작할 때 대기 사진을 분석하고 기다린다.
- 서버 여러 대: 분석 전에 `PhotoAnalysisStore.claim`(조건부 UPDATE)으로 사진을 가져가고 표(`assets.analysis_claim`)를 받는다. 기한 2분을 분석하는 동안 30초마다 늘린다. 결과는 표가 같을 때만 저장한다. 광고 제작이 기다리는 사진을 다른 서버가 분석 중이면 기다리고, 끝나지 않으면 작업을 미룬다(`TryLater`) (V37, docs/deploy.md 7장).
- 테스트: `catalog/application/PhotoAnalysisTest`·`PhotoClaimTest`·`flow/PhotoOrderFlowTest`.

`DocumentJob.java`: `JobHandler` 구현(`JobKind.DOCUMENT`). 작업 payload의 `documentId`로 `ReadDocument`를 부르고 진행 단계(READ·EXTRACT)를 `JobQueue`에 알린다. 읽을 수 없는 문서(`DocumentReader.Unreadable`)는 다시 하지 않는 실패로 바꾸고, 끝내 실패하면 문서에 실패 문구를 남긴다. 읽는 사이 문서가 지워졌으면 아무것도 하지 않는다. 광고·글 제작과 같은 `platform/job` 대기열을 쓴다.
