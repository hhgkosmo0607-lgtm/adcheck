# AI 활용 설계 — GVC 지원 모델 세 가지를 단계별로 나눠 쓰기

GVC AI Development Credit Program이 주는 것은 세 가지다: **자체 GPU 서버의 Coding LLM API**, **OpenAI API**, **Anthropic Claude API**.
이 문서는 서비스의 AI 호출 단계를 이 셋에 어떻게 나눌지, 그러려면 코드를 어떻게 바꿀지 정한다.

## 구현 상태 (2026-11-26)

코드는 `backend/src/main/java/app/adcheck/platform/ai`에 있다. `LLM_PROVIDER=routed`일 때만 켜지고, 그 밖의 값에서는 예전 경로 그대로다.
실제 키가 없어 **가짜 HTTP 서버·가짜 제공자로만 검증했다.** 실제 호출은 아직 한 번도 하지 않았다.

| 설계 (5장) | 상태 | 어디에 |
|---|---|---|
| 제공자 추가 (Claude·OpenAI·자체 GPU) | 됨 | `AnthropicProperties`·`OpenAiProperties`·`GpuProperties`, `ChatLlmClient.Provider` |
| 단계별 경로 | 됨 | `LlmRouter`·`LlmRoutes` |
| 설정표 | 됨 | `V31__ai_routing.sql` (`model_config`의 `provider`·`fallback_provider`, 등급 `GVC` 11줄) |
| Claude 어댑터 (4장) | 됨. Batch API는 안 함 | `AnthropicLlmClient` (공식 Java SDK `com.anthropic:anthropic-java:3.3.0`) |
| 입력 조건 (사진 → 이미지 되는 제공자) | 됨 | `LlmRouter` |
| 호출 규격 (JSON 스키마) | 됨. 스키마를 넘기는 곳은 page 모듈의 쓰기·고치기·검수 | `LlmCall.schema`·`LlmSchema`, `PagePrompts` |
| 비용 계산 | 됨. 기본 단가는 Claude만 | `ModelPrices` |
| 사용량 기록 | 됨 | `ai_usage.provider`·`cache_read_tokens`, `LlmUsage`, `GET /api/me/ai-usage` |
| 지출 한도 (제공자별 월 한도) | 됨 | `ProviderBudget`·`ProviderSpend` |
| 사용자별 하루 제작 건수 한도 | **안 함** (이번 범위 밖. 기존 `adcheck.limits.daily-generations`는 그대로) | |
| 서버 쪽 거절 fallback (`fallbacks`) | **안 함** (아래) | |

### 설계와 달라진 점

- **경로 덮어쓰기 변수 이름.** 1순위 제공자를 바꾸는 변수는 `ADCHECK_LLM_ROUTE_<단계>=provider[:model]`로 새로 뒀다. 설계에 적은 `ADCHECK_LLM_MODELS_<단계>`는 routed에서 1순위의 **모델만** 바꾼다.
- **`FACTS`·`MATERIALS`의 갈림은 표가 아니라 코드에 있다.** 표에는 1순위 OpenAI·예비 Claude만 적고, "사진 없이 글만 있으면 자체 GPU 먼저"는 `LlmRouter`가 정한다 (`Stage.extraction()`). 글만 있을 때 순서는 자체 GPU → Claude(`claude-haiku-5-5`) → OpenAI이고, 한 호출에서 실제로 부르는 제공자는 둘까지다.
- **사진이 있는 `DESIGN`은 Claude로 간다.** `DESIGN`의 1순위는 자체 GPU인데, 카드 디자인 호출에는 사진이 붙을 수 있고 자체 GPU의 이미지 지원은 미확인(기본 꺼짐)이다. 그때는 예비인 Claude(기본 모델)가 받는다. 자체 GPU가 이미지를 받으면 `GPU_LLM_IMAGES=true`로 켠다.
- **예비로 넘기는 실패 종류.** 한도·장애·거절·잘못된 응답에 더해 인증 실패(401·403)·잔액 부족(402)도 예비로 넘긴다 (제공자마다 키가 달라서). 한도·인증·잔액은 15분, 장애는 2분 그 제공자를 뒤로 미룬다. 거절·잘못된 응답은 미루지 않는다.
- **거절은 새 실패 종류 `REFUSED`.** 작업 재시도 대상이 아니다 (같은 모델에 다시 물어도 같다). 예비 제공자로만 넘긴다.
- **모델 칸.** `model_config.model`은 not null이라 등급 `GVC` 줄은 빈 글자(`''`)로 "그 제공자의 기본 모델"을 뜻한다.
- **지출 80%의 대상 단계**는 `Stage.bulk()`: `DESIGN`·`FACTS`·`MATERIALS`·`SPECS`·`REVIEWS`·`BRIEF`. 달은 UTC 기준이고 합은 1분 동안 기억한다. 비용을 모르는 호출(단가 없는 OpenAI 모델)은 합에 들어가지 않으므로, **OpenAI 한도를 쓰려면 `LLM_PRICES`에 단가를 넣어야 한다.**
- **Claude 비용의 캐시 쓰기**는 입력 단가의 1.25배(5분 캐시)로 셈한다. `claude-haiku-5-5`는 캐시 읽기 단가를 받지 않아 입력 단가로 셈한다 (낮게 잡지 않는다).
- **스트리밍 단계**는 설정(`adcheck.anthropic.stream-stages`, 기본 `COPY`·`DESIGN`)이다. 스트리밍은 최대 32,000토큰, 그 밖은 16,000토큰.
- **서버 쪽 거절 fallback은 넣지 않았다.** Java SDK 문서에 호출 방법(빌더 메서드)이 나와 있지 않고, 문서가 다루는 대상도 다른 모델이며 `claude-haiku-5-5`는 `fallbacks`를 보내면 400이다. SDK jar에 `BetaRefusalFallbackInterceptor` 같은 클래스는 있으나 추측으로 쓰지 않았다. 거절은 `LlmRouter`가 예비 제공자로 넘긴다.
- **OpenAI 호환 중계 주소로 Claude를 부르는 경로는 만들지 않았다** (4장 끝의 경우). GVC 키가 그런 형태면 따로 정해야 한다. Anthropic 형식의 중계 주소는 `ANTHROPIC_BASE_URL`로 된다.

### 구독 명령줄로 실제 Claude 확인 (2026-11-28)

API 키 대신 Claude 구독 명령줄(`backend-claude-cli-account2`, `claude-opus-5-5`)로 데일리 크로스백(확정 사실 4개)의 글을 만들었다. 개발 확인용 경로다.

| 결과물 | 쓰기(COPY) 출력 | 검수(REVIEW) 출력 | 걸린 시간 | 검수 |
|---|---|---|---|---|
| 블로그 글 (1차) | 1,925토큰 | 359토큰 | 약 26초 | 통과 |
| 상세페이지 | 944토큰 | 334토큰 | 약 16초 | 통과 |
| 블로그 글 (지시문 고친 뒤) | 1,740토큰 | 373토큰 | 약 24초 | 통과 |

- 명령줄이 찍는 입력(호출마다 약 1만 8천)은 대부분 명령줄 자체의 지시문이다. 그래서 서비스가 보낸 지시문·글을 그대로 남겨(`ADCHECK_CLI_DUMP_DIR`) 도구 없이 다시 보내 재고, 명령줄 기본값(약 940토큰)을 뺐다. 서비스의 실제 입력은 다음과 같다.

| 호출 | 입력 | 출력 (3회·2회 실측) |
|---|---|---|
| 블로그 쓰기 (COPY) | 약 1,900 | 1,655~1,925 |
| 블로그 검수 (REVIEW) | 약 1,500 | 207~373 |
| 상세페이지 쓰기 (COPY) | 약 1,800 | 878~944 |
| 상세페이지 검수 (REVIEW) | 약 1,300 | 334~559 |

- API 요금으로 환산 (100만 토큰당, Opus 5.5 입력 $4·출력 $20, Sonnet 5.5 $2·$10, 캐시 없이):

| 결과물 1건 (쓰기+검수) | Opus 5.5 | Sonnet 5.5 |
|---|---|---|
| 블로그 글 | $0.051~0.060 | $0.026~0.030 |
| 상세페이지 | $0.037~0.042 | $0.018~0.021 |

- 출력에는 생각(thinking) 토큰이 들어 있고, 명령줄의 생각 수준은 서비스의 API 설정과 다를 수 있다. 지시문이 1,300~1,900토큰이라 캐시 최소 길이에 못 미쳐 캐시 할인은 거의 없다고 본다.
- 단계별 경로(2장)대로면 검수는 OpenAI가 맡으므로 Claude 몫은 쓰기만이다: 블로그 약 $0.043, 상세페이지 약 $0.025 (Opus 5.5). OpenAI 검수 원가는 모델이 정해진 뒤 잰다.
- 인스타 캐러셀(`ad` 모듈)은 2026-11-29에 쟀다 (아래).
- 모든 문장이 확정 사실 번호를 달았고, 자료에 없는 숫자나 최상급은 나오지 않았다.
- 1차 블로그에서 AI가 사실에 없는 주의 문장("폭우 속이나 물에 잠기는 상황에서는 물이 들어갈 수 있어요")을 안내(NOTICE) 블록으로 썼다. 화면은 이것을 브랜드 필수 고지로 보고 고칠 수 없게 막았다. 안내 블록은 코드만 붙이게 바꾸고(`BlockType.read`), 지시문에서 NOTICE를 뺐다. 고친 뒤 다시 만든 글에는 그런 문장이 없었다.

### 인스타 캐러셀 실측 (2026-11-29)

같은 경로로 데일리 크로스백의 인스타 광고 1건(정보형, 사진 없이 글 카드 8장, 고른 사실 3개)을 만들었다. 호출은 7번이었다.
입력은 남긴 지시문·글의 글자 수에 블로그 실측에서 얻은 비율(약 0.45토큰/글자)을 곱해 셈했고, 명령줄이 찍은 입력에서 명령줄 몫(약 1만 6천)을 뺀 값과 300토큰 안에서 맞았다.
출력은 서비스의 사용 기록(`ai_usage`)에 남은 값이다.

| 호출 | 경로상 제공자 | 입력 | 출력 |
|---|---|---|---|
| 기획 (PLAN) | Claude | 약 3,000 | 2,014 |
| 문구 (COPY) | Claude | 약 8,400 | 3,878 |
| 문구 고치기 (COPY) | Claude | 약 4,700 | 426 |
| 검수 2회 (REVIEW) | OpenAI | 약 7,200 | 437 |
| 카드 디자인 2회 (DESIGN, 검사에 걸려 한 번 고침) | 자체 GPU | 약 13,900 | 2,998 (첫 회만 기록) |

- **Claude 몫 (기획 + 문구 2회): Opus 5.5로 약 $0.19**, Sonnet 5.5로 약 $0.10.
- 모든 호출을 Opus 5.5로 돌리면 약 $0.31에 디자인 고치기 출력이 더해진다.
- 처음 어림(이전 기록 5건, 1건 상한 $0.12)보다 비싸다. 문구 지시문이 길고(약 1만 2천 자) 기획·문구 출력이 길어서다.
- 월 1,000건(블로그 400·상세 300·인스타 300) 기준 Claude 몫은 약 $82다 (인스타 $57, 블로그 $17, 상세 $8).
- 디자인 고치기 호출의 사용량이 기록에 빠져 있다. 따로 확인할 것.

### 실제 키를 받은 뒤 확인할 것

1. Claude 한 번 호출: SDK 3.3.0은 가짜 서버에 키를 `Authorization: Bearer`로 보냈다. 실제 주소(또는 GVC 중계 주소)가 받는지 본다
2. `claude-opus-5-5`·`claude-haiku-5-5`에서 `output_config.effort`와 구조화 출력(page 스키마)이 400 없이 되는지
3. 지시문이 캐시되는지: 두 번째 호출의 `ai_usage.cache_read_tokens`가 0보다 큰지 (지시문이 캐시 최소 길이보다 짧으면 0)
4. `OPENAI_MODEL`·`GPU_LLM_MODEL`을 정해 넣고, OpenAI 단가를 `LLM_PRICES`에 넣는다. OpenAI 모델이 `temperature`·`json_schema`를 받는지, 자체 GPU의 JSON 모드·이미지 지원(`GPU_LLM_JSON_MODE`·`GPU_LLM_IMAGES`)
5. `LLM_BUDGET_ANTHROPIC`·`LLM_BUDGET_OPENAI`를 크레딧에 맞춰 정한다
6. 종류별 10건씩 돌려 `ai_usage`로 원가를 잰다 (3장)

## 0. 코드로 하는 일과 AI에 맡기는 일

먼저 AI가 꼭 필요한 일인지 가른다. **틀리면 안 되는 일(숫자 대조, 금지 표현, 고지, 그리기)은 코드가 하고, 문장을 쓰거나 읽고 판단하는 일만 AI에 맡긴다.**
코드 단계는 AI 비용이 없고, 같은 입력이면 늘 같은 결과를 낸다. AI가 쓴 글·뽑은 사실·짠 디자인은 코드 검사를 한 번 더 거친다.

| 흐름 | 단계 | 누가 | AI라면 어느 제공자 (2장) |
|---|---|---|---|
| 자료 → 사실 | 판매 페이지·문서 읽기 (글, 사진 목록) | 코드 | |
| | 사진·스캔 쪽의 글자 옮겨 적기 | AI (`FACTS`, 이미지 붙음) | OpenAI |
| | 사실 후보 뽑기 (브랜드에 한꺼번에 올린 자료는 사실마다 제품 이름도 붙임) | AI (`FACTS`·`MATERIALS`) | 사진 있으면 OpenAI, 글만 있으면 자체 GPU |
| | AI가 붙인 제품 이름을 기존 제품과 맞추기, 없으면 새 제품 만들기 | 코드 (`ProductNames`·`ReadDocument`) | |
| | 인용이 원문에 있는지, 숫자가 인용에 있는지, 질병·최상급 표현 거르기 | 코드 (`FactSuggester`·`ReadDocument`) | |
| | 사실 확정·수정, 확정 사실끼리 값 충돌 막기 | 사람 + 코드 (`ManageProductFacts`·`FactClashes`) | |
| | 상세 정보 표·후기 원문·요청 해석 | AI (`SPECS`·`REVIEWS`·`BRIEF`) | 자체 GPU |
| 블로그·상세페이지 | 기획과 글쓰기 | AI (`COPY`) | Claude |
| | 구역 정리, 사실 잠금 (근거 번호가 안 맞는 문장 빼기) | 코드 (`PageAssembly`·`FactLock`) | |
| | 규칙 검수 (숫자·조건·금지 표현·이전 값) | 코드 (`PageRules`) | |
| | 걸린 문장 한 번 다시 쓰기 | AI (`COPY`, 걸렸을 때만) | Claude |
| | 그래도 걸린 문장 빼기, 가격 줄·필수 고지 붙이기 | 코드 (`FactLock`·`PageAssembly`) | |
| | 의미 검수 ("확인 필요" 표시만, 막지 않음) | AI (`REVIEW`) | OpenAI |
| | 상세페이지 그리기 (정해진 틀 + 크로미움으로 찍기) | 코드 (`DetailRenderer`) | |
| | 화면에서 고친 문장 다시 검수, 실패 남으면 내보내기 막기 | 코드 (`EditPage`·`ReviewText`) | |
| 인스타 캐러셀 | 기획·문구 | AI (`PLAN`·`COPY`) | Claude |
| | 사진 고르기·사진 종류 붙이기 | AI (`PHOTO`·`PHOTO_KIND`) | OpenAI |
| | 기본 틀 카드 그리기 (배치·색·글 맞춤) | 코드 (`TemplatePainter`·`Chromium`) | |
| | AI 디자인 카드 HTML 짜기 (서버 설정과 고른 틀이 AI 디자인일 때만) | AI (`DESIGN`) | 자체 GPU |
| | AI 디자인의 글자 크기·여백·대비·넘침 검사. 걸리면 AI가 고치고, 끝내 안 되면 기본 틀로 그리기 | 코드 (`CardMaker`·`DesignLimits`·`LengthCheck`) | |
| 공통 | 사용량·비용 기록, 제공자별 지출 한도 | 코드 (`ai_usage`·`ProviderBudget`) | |

"자체 GPU"는 GVC가 운영하는 Coding LLM 서버다. 우리 컴퓨터에서 돌리는 모델이 아니다. 구독 명령줄(`backend-claude-cli*`)과 우편함(`backend-mailbox`) 경로는 개발 확인용이며 고객 요청에는 쓰지 않는다.

## 1. 나누는 원칙

| 원칙 | 내용 |
|---|---|
| 글의 품질이 구독을 좌우한다 | 고객이 읽는 문장(기획·문구)은 가장 좋은 모델에 맡긴다 |
| 쓴 모델이 검사하지 않는다 | 의미 검수는 글을 쓴 모델과 **다른 회사 모델**로 한다 (Briefly에서 미뤄 둔 숙제) |
| 양이 많고 모양이 정해진 일은 싼 곳으로 | 자료에서 뽑기, 코드(HTML·CSS) 짜기는 자체 GPU 서버로 보낸다 |
| 한 곳이 막혀도 멈추지 않는다 | 단계마다 다른 제공자의 예비 모델을 둔다 |
| 크레딧은 유한하다 | 제공자별 지출 한도를 두고, 넘으면 싼 경로로 내린다 |

## 2. 단계별 배정

| 단계 (코드의 `Stage`) | 하는 일 | 1순위 | 예비 | 이유 |
|---|---|---|---|---|
| `PLAN` | 광고·글의 기획 (타깃, 핵심 메시지, 쓸 사실) | **Claude** | OpenAI | 판단이 필요한 단계 |
| `COPY` | 인스타 문구, 블로그 글, 상세페이지 글, 걸린 문장 다시 쓰기 | **Claude** | OpenAI | 한국어 문장 품질 |
| `REVIEW` | AI 의미 검수 (사실과 뜻이 다른 문장 찾기) | **OpenAI** | 자체 GPU | 글을 쓴 Claude와 다른 계열 |
| `PHOTO`·`PHOTO_KIND` | 사진 보고 고르기, 사진 종류 붙이기 | **OpenAI** | Claude | 이미지 인식이 필요. 자체 GPU 모델의 이미지 지원 여부는 미확인 |
| `FACTS`·`MATERIALS` | 판매 페이지 글·사진에서 사실 후보 뽑기 | **OpenAI** (사진 있을 때) / **자체 GPU** (글만 있을 때) | Claude | 뽑은 뒤 인용을 원문과 대조하므로 모델이 약해도 틀린 것은 걸러진다 |
| `SPECS`·`REVIEWS`·`BRIEF` | 상세 정보 표, 후기 원문, 요청 해석 (짧고 정해진 JSON) | **자체 GPU** | OpenAI | 양이 많고 단순 |
| `DESIGN` | 카드 HTML·CSS 짜기 | **자체 GPU** | Claude | 코딩 모델에 맞는 일이고 출력이 길어 가장 비싼 단계 |

요약하면 **Claude는 쓰기, OpenAI는 보기와 검사, 자체 GPU는 뽑기와 코드**를 맡는다.

## 3. 모델

| 제공자 | 단계 | 모델 | 비고 |
|---|---|---|---|
| Claude | `PLAN`·`COPY` | `claude-opus-5-5` (입력 $4 / 출력 $20, 100만 토큰당) | 비용을 줄이려면 `claude-sonnet-5-5`($2 / $10)로 바꿀 수 있다. 선택 사항 |
| Claude | 예비로 불릴 때의 뽑기·사진 | `claude-haiku-5-5` ($0.10 / $0.50) | |
| OpenAI | `REVIEW`·사진·뽑기 | 선정 뒤 GVC가 여는 모델 목록을 보고 정한다 | 이미지 입력이 되는 모델이어야 한다 |
| 자체 GPU | 뽑기·`DESIGN` | GVC가 올려 둔 Coding LLM | 모델 이름·컨텍스트 길이·JSON 모드·이미지 지원을 선정 뒤 확인 |

### 비용 어림

Briefly 기록(2026-10-08, 표본 5건)에서 인스타 광고 1건은 입력 약 6,600~10,200토큰, 출력 약 1,700~3,900토큰이었다. 이 양을 **전부 한 모델로** 처리한다고 가정한 상한이다. 생각(thinking) 토큰은 출력 요금으로 더 붙으므로 실제는 이보다 높을 수 있다.

| 전부 이 모델이면 | 1건 상한 | $200으로 |
|---|---|---|
| Claude Opus 5.5 | 약 $0.12 | 약 1,600건 |
| Claude Sonnet 5.5 | 약 $0.06 | 약 3,300건 |
| Claude Haiku 5.5 | 약 $0.003 | 6만 건 이상 |

2장대로 나누면 Claude는 `PLAN`·`COPY`만 맡으므로 이보다 적게 든다. 블로그 글과 상세페이지는 구독 명령줄로 잰 값이 위 "구독 명령줄로 실제 Claude 확인"에 있다 (Claude 몫: 블로그 약 $0.043, 상세페이지 약 $0.025, Opus 5.5). 실제 키를 받으면 종류별로 10건씩 돌려 `ai_usage`에서 다시 잰다.

## 4. Claude 호출 방식

지금의 AI 연결층은 OpenAI 호환 `chat/completions` 하나로 모든 제공자를 부른다. OpenAI와 자체 GPU 서버는 그대로 쓰면 되지만, **Claude는 공식 Java SDK(Messages API)로 따로 부른다.** 호환 주소로 돌려 부르면 아래 기능을 쓸 수 없다.

| 항목 | 설계 |
|---|---|
| JSON 받기 | 구조화 출력(`output_config.format`에 JSON 스키마)으로 받는다. 지금의 "답에서 JSON 찾아 꺼내기"는 다른 제공자용으로만 남긴다 |
| 생각 깊이 | Opus 5.5는 생각을 끌 수 없다. `output_config.effort`로 조절한다: `PLAN`은 `medium`, `COPY`는 `low`에서 시작해 품질을 보고 올린다 |
| 온도 | Opus 5.5는 `temperature`를 보내면 400이다. `LlmCall`의 온도 값은 Claude 경로에서 보내지 않는다 |
| 지시문 캐싱 | 단계별 지시문(시스템 프롬프트)을 고정 부분으로 앞에 두고 `cache_control`을 건다. 제품마다 바뀌는 사실 목록은 뒤에 둔다. 지시문이 캐시 최소 길이보다 짧으면 캐시되지 않으므로 `cache_read_input_tokens`로 확인한다 |
| 거절 처리 | `stop_reason`이 `refusal`이면 내용을 읽지 않고 실패로 돌려 예비 제공자로 넘긴다 |
| 긴 출력 | 상세페이지처럼 출력이 길면 스트리밍으로 받는다 |
| 급하지 않은 일 | 나중에 만들 "주간 자동 제안"은 Batch API(절반 값)로 보낸다 |

GVC가 주는 키가 Anthropic 직접 키가 아니라 **중계 주소(OpenAI 호환 게이트웨이)** 일 수도 있다. 그 경우에는 SDK를 쓸 수 없으니 기존 호환 경로로 부르고, 위 표의 기능 중 되는 것만 쓴다. 선정 뒤 가장 먼저 확인할 것이다.

## 5. 코드 변경 (`platform/ai`)

| 변경 | 내용 |
|---|---|
| 제공자 추가 | `Provider`에 `ANTHROPIC`·`OPENAI`·`GPU`. 각각 키·주소·시간 제한 설정 (`ANTHROPIC_API_KEY`, `OPENAI_API_KEY`, `GPU_LLM_BASE_URL`·`GPU_LLM_API_KEY`) |
| 단계별 경로 | 지금은 서버 전체가 제공자 하나를 쓴다. `LlmRouter`(새 `LlmClient` 구현)가 단계마다 제공자와 모델을 고른다 |
| 설정표 | `model_config`에 `provider`·`fallback_provider` 칸을 더하고 등급 `GVC` 줄을 넣는다 (새 마이그레이션). 환경 변수 `ADCHECK_LLM_MODELS_<단계>`로 덮어쓰기는 그대로 |
| Claude 어댑터 | `AnthropicLlmClient`: 공식 Java SDK, 4장의 규칙 |
| 입력 조건 | 사진이 있는 호출은 이미지가 되는 제공자로만 보낸다 (`FACTS`의 갈림) |
| 호출 규격 | `LlmCall`에 JSON 스키마(선택)를 더한다. 스키마가 있으면 Claude·OpenAI는 구조화 출력으로, 자체 GPU는 지원하면 JSON 모드로 |
| 비용 계산 | 지금은 응답의 `cost` 값(OpenRouter)만 읽는다. 직접 제공자는 값을 주지 않으므로 모델별 단가표(설정)로 계산해 `ai_usage.cost_usd`에 넣는다. 자체 GPU는 0으로 적되 토큰은 남긴다 |
| 사용량 기록 | `ai_usage`에 `provider` 칸 추가. 캐시에서 읽은 토큰도 따로 적는다 |
| 지출 한도 | 제공자별 월 한도(설정). 80%를 넘으면 `DESIGN`·뽑기를 자체 GPU로만 보내고, 100%면 그 제공자를 예비로 돌린다. 사용자별 하루 제작 건수 한도는 이번 범위 밖이다 (기존 `adcheck.limits.daily-generations`만 있음) |

page 모듈은 `Stage.COPY`·`Stage.REVIEW`를 쓰고 있어 위 배정을 그대로 따른다. 종류별 원가를 따로 보려면 `ai_usage`의 단계 이름에 결과물 종류를 붙이는 것으로 충분하다.

## 6. 신청서에 적을 말

- **왜 세 가지를 다 고르나:** 쓰기(Claude), 검사·이미지(OpenAI), 뽑기·코드(자체 GPU)로 역할이 다르고, 서로의 예비가 된다.
- **예상 사용량:** 3장의 어림과 선정 전 실측(가짜 AI가 아닌 실제 호출 10건씩)을 근거로 적는다.
- **검증 방법:** 호출마다 제공자·모델·토큰·비용을 기록하므로, 결과물 1건당 원가와 제공자별 사용량을 그대로 보고할 수 있다.

## 7. 선정 뒤 확인할 것

1. 키의 형태: 제공자 직접 키인가, GVC 중계 주소인가
2. 자체 GPU 모델의 이름, 컨텍스트 길이, JSON 모드, 이미지 입력, 동시 요청 한도
3. OpenAI에서 쓸 수 있는 모델 목록
4. 크레딧이 제공자별로 나뉘는가, 합쳐서 한도인가
5. 유료 고객의 실사용에도 쓸 수 있는가
