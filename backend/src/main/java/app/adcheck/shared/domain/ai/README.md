# shared/domain/ai — AI 단계와 사용량

광고 제작과 제품 장점 후보 찾기, platform의 AI 연결이 함께 쓰는 순수 값이다.

| 파일 | 역할 |
| --- | --- |
| `AiCaller.java` | AI 호출자의 ScopedValue. HTTP·작업·사진 스레드의 좁은 범위에 사용자만 넣고 키는 넣지 않음 |
| `Stage.java` | BRIEF·PLAN·COPY·REVIEW·PHOTO·PHOTO_KIND·FACTS·REVIEWS·SPECS·DESIGN 호출 단계와 MATERIALS 기록 단계 |
| `LlmUsage.java` | 호출별 단계·모델·입력 토큰·출력 토큰·달러 비용·걸린 시간 |
| `UsageCarrying.java` | 사용량 줄을 지닌 실패 (AI 호출 실패). `UsageCarrying.of(예외)`로 원인까지 찾아 꺼내 실패 기록에 더한다 |

## 규칙·테스트

- 자바 표준만 쓴다. 업무 모듈·platform·프레임워크에 의존하지 않는다.
- 결과물 JSON(`contents.usage`)의 칸 이름·값 모양은 유지한다.
- AI 호출 구현은 [platform/ai](../../../platform/ai)에 있다.
- `architecture/ArchitectureTest` A1·A8, `platform/ai/ChatLlmClientTest`, 기존 엔진·흐름 테스트로 확인한다.

## AI 사용량

`AiUsageEntry.java`는 호출의 연결 대상·작업 결과를 담는다. `LlmUsage.java`는 출력에 포함된 생각 토큰을 따로 보관하고 예전 JSON의 누락 값은 0으로 읽는다.

`Stage.REVIEWS`는 판매 페이지 후기 후보 찾기 단계다. ai_usage의 단계 문자열로 저장하며 비용 보고에서는 FACTS와 함께 제품 준비 비용으로 센다.

`Stage.SPECS`: 판매 페이지 상세 정보 후보 찾기. 모델 설정은 V22, 비용 보고는 FACTS·REVIEWS와 함께 제품 준비 비용.
`Stage.PHOTO_KIND`는 사진을 올릴 때 한 장의 종류를 붙이는 단계다. 광고 요청과 묶이지 않고(product_id만) 비용 보고에서는 제품 준비 비용으로 센다.

`Stage.MATERIALS`는 광고 생성 중 자동 참고 재료를 추출한 사용량 기록 단계다. AI 호출은 FACTS 모델을 사용하며 MATERIALS 모델 설정 행은 필요하지 않다. 호출 사용량의 단계만 MATERIALS로 바꾸고 토큰·비용·시간은 보존한다. `Stage.called()`가 false라 운영 시작 검사(`LlmRouter.unreachableStages`)는 이 단계를 보지 않는다.

`Stage.light()`는 답이 짧고 정해진 모양이라 가벼운 모델로 충분한 단계(BRIEF·PHOTO_KIND·SPECS·REVIEWS)다. Gemini에서는 이 단계만 예비 모델을 먼저 부른다.

`LlmUsage`에는 실제로 부른 제공자(`provider`)와 캐시에서 읽은 입력 토큰(`cacheReadTokens`)이 있다. 둘 다 모르면 null이다 (예전 기록·가짜 AI). `withStage`는 기록 단계만 바꾸고 나머지는 보존한다.

`Stage.bulk()`는 양이 많고 모양이 정해진 단계(DESIGN·FACTS·MATERIALS·SPECS·REVIEWS·BRIEF), `Stage.extraction()`은 판매 페이지에서 사실을 뽑는 단계(FACTS·MATERIALS)다. 단계별 경로(`platform/ai/LlmRouter`)가 지출 한도와 사진 유무에 따라 싼 경로를 고를 때 쓴다.
