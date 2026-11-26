# catalog/adapter/in — 요청 받기

[web](web)의 컨트롤러가 입력을 검사하고 유스케이스를 부른다. [job](job)의 `PhotoAnalysisWorker`는 DB에 남은 분석 전 사진을 전용 실행기로 넘긴다.
