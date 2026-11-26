# catalog/adapter/in/job — 사진 분석 시작

`PhotoAnalysisWorker.java`는 2초마다 DB의 분석 전 사진을 `PhotoAnalysis`에 넘긴다. 분석 완료를 기다리지 않는다. 광고의 `platform/job` 큐와 실행기를 공유하지 않는다.

- `briefly.photo-analysis.enabled`: 자동 분석 여부. 생략하면 `briefly.worker.enabled`를 따르며 기본은 true.
- `briefly.photo-analysis.poll-interval`: 조회 간격, 기본 2s.
- `briefly.photo-analysis.concurrency`: 전용 실행기의 동시 분석 수, 1~2(기본 2).
- 자동 분석을 꺼도 광고 제작 작업은 시작할 때 대기 사진을 분석하고 기다린다.
- 테스트: `catalog/application/PhotoAnalysisTest`·`flow/PhotoOrderFlowTest`.
