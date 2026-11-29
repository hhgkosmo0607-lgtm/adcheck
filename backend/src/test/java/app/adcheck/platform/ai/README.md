# 테스트

## AI 사용량

`ChatLlmClientTest.java`는 로컬 HTTP 응답의 생각 토큰 해석·누락 기본값도 확인한다.
- `AiUsageRepositoryTest`: 기록부 쓰기가 실패해도 오류가 호출한 쪽으로 번지지 않음, 빈 사용량은 쓰지 않음

`ChatLlmClientTest`의 모델 설정은 SPECS도 제품 준비용 모델로 다룬다.

`UserAiRoutingTest.java`: 가짜 HTTP 서버로 사용자별 경로·키·모델 설정표·비용·401/402/403 기본 AI 전환·예비 모델·로그 비밀값 제외를 검사한다.

## 단계별 경로

실제 AI는 부르지 않는다. `AnthropicLlmClientTest`·`ChatRoutedProviderTest`는 로컬 가짜 HTTP 서버, `LlmRouterTest`는 가짜 제공자·가짜 지출 합·움직이는 시계를 쓴다. `AiRoutingDbTest`는 내장 DB에서 V31 경로표와 사용량의 새 칸을, `LlmRouterWiringTest`는 `adcheck.llm.provider=routed`로 띄운 서버의 배선을 본다. `ModelPricesTest`는 단가 계산.
