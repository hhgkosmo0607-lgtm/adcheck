# platform/ai — AI 공급자 연결

호환 chat/completions API를 부른다. 기본 운영 경로는 Gemini이며, OpenRouter를 연결한 사용자는 자신의 키와 크레딧을 쓴다.

## 운영 설정

| 설정 | 값·뜻 |
| --- | --- |
| `UserAiKeys.java` | 사용자 OpenRouter 키 조회·문제 표시·사용 시각 기록 포트. 계정 모듈을 참조하지 않음 |
| `GEMINI_API_KEY` | 운영 Gemini API 키. 로컬은 `backend/.env`, 운영은 환경 변수로 넣는다 (docs/deploy.md) |
| `LLM_PROVIDER` | `gemini`로 지정 |
| 기본 모델 | `gemini-3.6-flash` (`GeminiProperties.model`) |
| 예비 모델 | `gemini-3.5-flash-lite` (`GeminiProperties.fallbackModel`). 답이 짧은 단계(`Stage.light`: 요청 해석·사진 종류·상세 후보·후기 찾기)는 이 모델을 먼저, 기본 모델을 예비로 (`LLM_MODEL`로 모든 단계 모델을 정하면 이 나눔은 없음) |
| `LLM_MODEL` · `LLM_FALLBACK_MODEL` | 모든 단계에 쓸 모델·예비 모델을 덮어쓰기 |
| `ADCHECK_LLM_MODELS_<단계>` | 단계별 모델 지정. 전체 모델 지정보다 앞선다 |

다른 AI 제공자로 바꿀 수 있다 (설정 `LLM_PROVIDER`·`LLM_MODEL`).

- 이 컴퓨터만의 비밀이 아닌 설정은 `backend/local.properties`에 둔다. 키는 넣지 않는다
- 실제 호출 제공자와 모델은 서버 시작 로그와 호출별 사용량에서 확인한다
- 운영 설명은 [ai-provider.md](../../../../../../../../docs/design/ai-provider.md), 비교 시험 도구는 [tools/ad-trial](../../../../../../../../tools/ad-trial/README.md)를 본다

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `ChatLlmClient.java` | AiCaller의 사용자 키가 있으면 OpenRouter 모델 설정표의 후보를 쓰고, 없으면 서비스 기본 후보를 쓰는 흐름. 사용자 키 401·402·403은 확인 필요로 표시한 뒤 기본 경로로 이어서 호출. 모든 후보가 붐비면(503) 10초 쉬고 한 바퀴 더(한도 429는 기다리지 않음). 기존 생성자·공급자 조회는 유지 |
| `ChatProviderSettings.java` | 공급자 선택·인증·주소·시간 제한·시작 로그용 모델 설명 |
| `ChatModelCandidates.java` | 단계별 모델 후보, 한도 15분·일시 장애 2분 쉬기. 주입한 `Clock`으로 판단 |
| `ChatRequestBody.java` | 글·이미지·JSON 형식·비용 요청 본문 |
| `ChatHttpTransport.java` | HTTP 전송·한 번 재시도·오류 분류·응답과 사용량 변환. HTTP 클라이언트는 공유하고 사용자 키는 호출 인자로만 받음. 오류 응답 본문은 기록하지 않음 |
| `ModelConfig.java` | 모델 설정표, 단계(BRIEF·PLAN·COPY·REVIEW·PHOTO·FACTS·DESIGN) |
| `LlmJson.java` | AI 답에서 JSON 꺼내기 (코드블록·앞뒤 설명 제거, 여러 개면 마지막 완결 객체, 문자열 속 줄바꿈 같은 제어 문자는 실패 뒤 한 번 너그럽게 다시 읽음) |
| `LlmCall.java · LlmResult.java · LlmImage.java · LlmException.java · LlmClient.java` | 호출·결과·사용량(원가 기록)·이미지·실패 종류·인터페이스 |
| `AiUsages.java` · `LlmClient.completeRecorded` | 부르고 사용량 줄 모으기. 성공이면 `LlmResult.usages()`(예비로 넘기기 전 실패한 시도 + 답), 실패면 `LlmException.usages()`(실패한 시도들, 라우터·`ChatLlmClient`를 거치지 않았으면 한 줄). `ChatLlmClient`도 모델 후보마다·사용자 키 실패마다 줄(`failed:모델`, 제공자)을 남긴다. `LlmException`은 shared의 `UsageCarrying`이라 업무 계층이 `UsageCarrying.of(예외)`로 꺼낸다 |

## 규칙·주의

- `LlmException`은 `shared.domain.RetryableFailure`로 재시도 여부와 최종 실패 문구를 제공한다 (장애·한도·잘못된 응답은 재시도)
- 업무 모듈·engine을 참조하지 않는다. 호출 단계·사용량은 shared의 값을 쓴다
- `ModelConfig`는 운영자 설정표를 읽으므로 `UserScopeGuardTest`의 JdbcClient 직접 사용 허용 이름을 유지한다
- 키는 로그·오류 메시지에 남기지 않는다
- 기본 경로는 Gemini로 카피와 검수를 처리한다. 코드의 법규 검사·근거 검사와 사용자 확인을 함께 적용한다

## 테스트

- `platform/ai/ChatLlmClientTest`: 인증 헤더, 예비 모델 전환(실패한 후보의 사용량 줄), 한도·장애 건너뛰기, Gemini 짧은 단계의 가벼운 모델 먼저, 모두 붐빌 때 한 번 쉬고 다시, 제공자별 요청, 모든 단계·단계별 모델 지정
- `platform/ai/LlmJsonTest`: 코드블록·설명 제거, 마지막 완결 JSON 선택, 문자열 속 줄바꿈, 잘못된 응답 처리
- `architecture/ArchitectureTest` A8·`architecture/ModuleCycleTest`: 의존 방향·새 순환 방지

LlmUsage·Stage는 [shared/domain/ai](../../shared/domain/ai)에 있다. 이 폴더는 AI 호출·JSON·모델 설정을 맡는다.

## AI 사용량

`AiUsageRepository.java`는 `AiUsageStore` 구현이다. 사용자 조건을 강제하고 호출 묶음을 따로 떨어진 트랜잭션(REQUIRES_NEW)으로 저장한다. 기록이 실패해도 경고 로그만 남기고 광고 제작·편집은 계속한다. 편집은 기록 단계에 `EDIT_`를 붙인다. `ChatHttpTransport.java`는 `completion_tokens_details.reasoning_tokens`를 읽는다. 출력 수에는 생각 토큰이 이미 포함되어 비용 계산 때 다시 더하지 않는다. 누락된 생각 토큰은 0이다.

모델 단계에 SPECS(판매 페이지 상세 정보 후보)가 추가된다. V22에서 FACTS와 같은 등급별 모델을 등록한다.

## 사용자 OpenRouter 경로

`AiCaller.USER`는 shared의 ScopedValue다. HTTP 인증 뒤 필터, 작업 대기열, 사진 분석·위치 찾기 스레드에서 넣고 범위가 끝나면 사라진다. `UserAiKeys` 구현은 account 어댑터가 제공한다. 사용자 경로는 `model_config`의 단계별 기본·예비 모델을 쓰며 서비스 Gemini 전용 모델 이름을 섞지 않는다. 사용자별 한도·붐빔 상태는 다른 사용자에게 전달하지 않는다.

`NEEDS_ATTENTION` 연결은 다시 연결할 때까지 서비스 기본 AI를 쓴다. 성공한 사용자 호출은 마지막 사용 시각을 기록한다. 응답의 모델 이름과 cost는 `ai_usage`에 그대로 전달한다. `UserAiRoutingTest.java`가 사용자 분리·사용자 키 거절·예비 모델·비용·로그 비밀값 제외를 가짜 HTTP 서버로 검사한다.

## 단계별 경로 (`LLM_PROVIDER=routed`)

단계마다 다른 제공자를 부른다: Claude는 쓰기, OpenAI는 보기와 검사, 자체 GPU는 뽑기와 코드. 설계와 구현 상태는 [docs/ai-routing.md](../../../../../../../../docs/ai-routing.md).
`LLM_PROVIDER`가 `routed`가 아니면 아래 클래스는 쓰이지 않고 위의 한 제공자 경로가 그대로 돈다. 실제 키로는 아직 검증하지 않았다 (가짜 서버 테스트만).

| 파일 | 역할 |
| --- | --- |
| `LlmRouter.java` | `LlmClient` 구현 (routed일 때만 생기고, 그때는 `ChatLlmClient`보다 먼저 쓰인다). 사용자 OpenRouter 키 경로 먼저 → 경로표의 1순위 → 예비 한 번. 실패한 시도는 사용량 줄(모델 `failed:<모델>`, 부른 provider)로 결과나 예외에 담는다. 청구 금액은 그 줄이 기록되면 `ProviderSpend` 합으로 한도에 든다 (따로 세지 않음). 설정 안 된 제공자·이미지를 못 받는 제공자·한도를 다 쓴 제공자는 부르지 않고 건너뛴다. 한도·인증·잔액 실패는 15분, 장애는 2분 그 제공자를 뒤로 미룬다. 시작 로그에 제공자 상태와 단계별 경로를 남긴다 |
| `LlmRoutes.java` | 경로표 읽기: `model_config`의 등급 `GVC` 줄 + 환경 변수 덮어쓰기 |
| `RoutedProvider.java` | 경로가 부르는 제공자 하나의 모양 (설정됐는지·기본 모델·이미지 지원·호출) |
| `AnthropicLlmClient.java` | Claude: 공식 Java SDK(Messages API). temperature·생각 끄기·강제 tool_choice·답 미리 채우기는 보내지 않는다. 생각 깊이는 `output_config.effort`, JSON은 스키마가 있으면 구조화 출력, 지시문에는 `cache_control`, `COPY`·`DESIGN`은 스트리밍. `stop_reason`이 refusal이면 `REFUSED`, max_tokens면 `BAD_RESPONSE` |
| `ChatRoutedProvider.java` | OpenAI·자체 GPU: 기존 `ChatHttpTransport`(chat/completions)를 그대로 쓴다. OpenAI는 스키마가 있으면 `response_format` json_schema, 자체 GPU는 설정에 따라 JSON 모드 또는 글 |
| `ModelPrices.java` | 모델별 단가표로 비용 계산 (응답에 cost가 없을 때). 기본 표는 Claude만, 그 밖은 `LLM_PRICES`. 모르는 모델은 null, 자체 GPU는 0 |
| `ProviderBudget.java` · `ProviderSpend.java` | 제공자별 월 지출 한도. 이번 달(UTC) `ai_usage.cost_usd` 합(실패 줄 포함)을 1분 기억한다. 서버 기억 속 따로 세는 값은 없다. 80%면 양 많은 단계를 자체 GPU 먼저, 100%면 그 제공자를 건너뜀. `ProviderSpend`는 모든 사용자의 합을 읽는 운영자 조회라 `UserScopeGuardTest` 허용 목록에 있다 |
| `LlmSchema.java` | 답의 모양(JSON 스키마). `LlmCall.withSchema`로 붙인다. 지원하지 않는 제공자는 무시한다 |

### 설정

| 환경 변수 | 뜻 |
| --- | --- |
| `LLM_PROVIDER=routed` | 단계별 경로 켜기 |
| `ANTHROPIC_API_KEY` · `ANTHROPIC_BASE_URL` · `ANTHROPIC_MODEL` | Claude 키·주소(비우면 SDK 기본)·기본 모델(기본 `claude-opus-5-5`, 날짜 접미사 없이) |
| `OPENAI_API_KEY` · `OPENAI_BASE_URL` · `OPENAI_MODEL` | OpenAI. 모델 기본값이 없다. 비어 있으면 "설정 안 됨"으로 건너뛴다 |
| `GPU_LLM_BASE_URL` · `GPU_LLM_API_KEY` · `GPU_LLM_MODEL` | 자체 GPU (OpenAI 호환). 주소나 모델이 비면 "설정 안 됨". 키는 없어도 된다 |
| `GPU_LLM_IMAGES` · `GPU_LLM_JSON_MODE` | 자체 GPU의 이미지 입력·JSON 모드 지원 (기본 둘 다 false) |
| `ADCHECK_LLM_ROUTE_<단계>` | 그 단계의 1순위를 `provider[:model]`로 (예: `ADCHECK_LLM_ROUTE_COPY=anthropic:claude-sonnet-5-5`). provider는 anthropic·openai·gpu |
| `ADCHECK_LLM_MODELS_<단계>` | routed에서는 1순위의 모델만 바꾼다 |
| `LLM_BUDGET_ANTHROPIC` · `LLM_BUDGET_OPENAI` | 월 지출 한도(USD). 비우면 한도 없음 |
| `LLM_PRICES` | 단가 추가: `모델=입력/출력[/캐시읽기]` (100만 토큰당 USD), 쉼표로 여러 개 |
| `ADCHECK_ANTHROPIC_EFFORT_<단계>` · `ADCHECK_ANTHROPIC_DEFAULT_EFFORT` | 단계별 생각 깊이 (기본 PLAN=medium, COPY=low, 그 밖 low) |

- 경로표를 바꾸려면 `model_config`의 등급 `GVC` 줄을 고치고 서버를 다시 띄운다 (모델 칸이 빈 글자면 제공자의 기본 모델)
- `FACTS`·`MATERIALS`는 사진이 없으면 자체 GPU를 먼저 부른다. 사진이 있는 호출은 이미지를 못 받는 제공자로 보내지 않는다 (사진이 붙은 `DESIGN`은 예비인 Claude로 간다)
- 사용량 기록에는 제공자(`provider`)와 캐시에서 읽은 토큰(`cache_read_tokens`)이 함께 남는다. Claude의 입력 토큰 수는 새로 읽은 것 + 캐시에 쓴 것 + 캐시에서 읽은 것이다
- 서버 쪽 거절 fallback(`fallbacks`)과 Batch API는 넣지 않았다

### 테스트 (실제 호출 없음)

- `AnthropicLlmClientTest`: 가짜 HTTP 서버로 요청 본문(모델·effort·temperature 없음·스키마·cache_control·스트리밍)과 응답(정상·refusal·max_tokens·401·402·403·429·5xx) 변환, 캐시 토큰·비용
- `LlmRouterTest`: 단계별 제공자, 사진 유무 갈림, 건너뛰기, 예비 전환, 쉬기, 덮어쓰기, 지출 80%·100%, 사용자 키 경로 우선, 실패한 시도의 사용량 줄과 지출 한도에 한 번만 세기·다시 띄워도 남기, 사용자 키 실패 줄(서비스 한도에 안 듦)
- `FailedAttemptUsageTest`(app.adcheck): 모든 AI 호출부가 실패한 시도의 줄을 잃지 않는지
- `ChatRoutedProviderTest`: OpenAI json_schema·비용, 자체 GPU의 글 받기·JSON 모드·비용 0
- `ModelPricesTest`, `AiRoutingDbTest`(V31 경로표·새 칸 저장·조회·API·지출 합·routed가 아니면 꺼짐), `LlmRouterWiringTest`(routed로 띄운 서버의 배선·설정 묶기)
