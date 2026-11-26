# config — 광고 조립

`AdConfig.java`: 요청·삭제(DeleteRequest의 RequestDataEraser·DeletedFiles 연결)·되묻기·재생성·편집·사진 교체·복원·조회·GenerateAd와 CopyEngine·PhotoPlanner·CardImages·CardMaker, AI·사진·렌더러 구현을 @Bean으로 조립한다. `CardImages`에는 카탈로그가 구현한 `PhotoFocusFinder`(예전 사진 제품 위치 채우기)를 넣는다. 재시도 수·디자인·누끼 설정 이름과 기본값은 유지한다.

LlmClient는 기존 @Primary 가짜 AI로 바꾸고, CardPainter는 @MockitoBean으로 바꿀 수 있다. RequestToPreviewFlowTest·ErrorContractTest 등 기존 흐름 테스트로 연결을 확인한다.

하루 생성 한도는 SubmitAd의 생성자 인자로 넘긴다. 저장·파일·작업 조회·시계·ID는 포트 구현을 주입한다.

SubmitAd·ContentVersions·RestoreVersion·GenerateAd에는 shared의 UnitOfWork를 주입해 짧은 저장 구간을 묶는다.

`CreateAd`에도 `Clock`을 주입한다. 요청 검사와 실제 제작이 같은 시계 포트를 쓴다.

## AI 사용량

`AdConfig.java`는 요청·제작·편집에 공통 AiUsageStore를 주입한다.

## 방향별 흐름과 지시문 v2

`AdConfig.java`는 `briefly.prompts.version`(기본 v2)을 PromptAssembler에 주입한다. v1로 설정하면 기존 시스템 지시문을 읽는다.
