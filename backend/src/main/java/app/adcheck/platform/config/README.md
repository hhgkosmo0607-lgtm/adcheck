# platform/config — 설정

`application.yml`의 `adcheck.*` 값을 묶는다. 로컬에서는 `backend/.env`(비밀값·접속 정보, 환경 변수 이름)와 `backend/local.properties`(이 컴퓨터의 개발 설정)를 함께 읽는다. 둘 다 git에 안 올리고, 예시는 `.env.example`·`local.properties.example`.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `AdcheckProperties.java` | 서버 환경 설정 (주소, 저장소, 인스타 앱·앱으로 돌아갈 주소, AI 연결, 하루 생성 상한·재시도 횟수 등) |
| `LlmProperties.java` | AI 제공자·모델 고르기 (`LLM_PROVIDER`·`LLM_MODEL`·`LLM_FALLBACK_MODEL`, 단계별 덮어쓰기). 쓰는 법은 [platform/ai](../ai/README.md) |
| `OpenRouterProperties.java` | OpenRouter API 키·base-url·timeout·PKCE auth-url·app-return-url. 기본 앱 주소 adcheck://ai/account/ai. Gemini와 분리 |
| `GeminiProperties.java` | Gemini 키·기본 모델·예비 모델·시간 제한 |
| `AnthropicProperties.java` · `OpenAiProperties.java` · `GpuProperties.java` | 단계별 경로(`LLM_PROVIDER=routed`)의 제공자 설정: 키·주소·기본 모델·시간 제한. Claude는 생각 깊이·스트리밍 단계·최대 토큰, 자체 GPU는 이미지·JSON 모드 지원 여부. OpenAI·자체 GPU의 모델은 기본값이 없다 |
| `LlmRoutingProperties.java` | 단계별 경로의 덮어쓰기(`ADCHECK_LLM_ROUTE_<단계>`)·제공자별 월 지출 한도·단가 추가 (`adcheck.llm` 아래) |
| `OpenApiConfig.java` | 화면 타입 자동 생성의 원본 문서(`/v3/api-docs`) |
| `WebConfig.java` | 웹 MVC 설정 (`UserId` 파라미터 해석기 등록 등) |
| `PublicAddress.java` | 운영 주소 검사 규칙 (https, localhost·사설·루프백·링크 로컬·CGNAT·IPv6 사설 막기, DNS는 묻지 않음). Origin 모양(경로·?·#·사용자 정보 없음), 뒤에 경로를 붙이는 기본 주소 모양(?·#·사용자 정보·끝의 / 없음), AI 제공자 주소(호스트가 있는 절대 http(s))도 본다. 화면 빌드의 `web/build-env.ts`와 같은 규칙 |
| `ProductionSettings.java` · `ProductionSettingsCheck.java` | 운영 설정 검사. `ADCHECK_ENV=production`이면 설정을 읽은 직후(DB에 붙기 전) 꼭 필요한 값이 빠졌거나 개발용인지 보고, 문제가 있으면 환경 변수 이름만 모아 알리고 시작을 멈춘다. 비우면 개발이라 검사하지 않는다. 값 앞뒤 공백·풀 수 없는 `${...}`도 이름만 알린다. routed에서 단계마다 부를 제공자가 있는지는 DB가 필요해 `LlmRouter`가 시작할 때 본다. 검사 목록: [docs/deploy.md](../../../../../../../../docs/deploy.md) 2장 |

## 규칙·주의

- 비밀 값(키·비밀번호)은 `backend/.env`(로컬)·환경 변수(운영, docs/deploy.md)로만. `local.properties`에 두지 않는다. 코드·로그에 남기지 않는다
- 시험용 값(`daily-generations`, 로컬 주소)은 배포 전에 지운다
- 운영에 꼭 필요한 새 설정을 더하면 `ProductionSettings`에도 검사를 더하고 docs/deploy.md 환경 변수 표에 적는다
- 테스트도 `application.yml`을 읽으므로 두 파일이 따라 들어온다. 그래서 테스트 설정(`src/test/resources/application-test.yml`)에서 Supabase 저장소·로그인 주소·서비스 키·AI 키·인스타 앱 비밀값·폰 알림 키를 모두 비우거나 로컬로 덮는다. OpenRouter의 API·로그인 주소도 로컬로 덮는다. 새 외부 연결 설정을 더하면 여기에도 덮는 값을 넣는다

## 테스트

- `platform/config/TestSettingsTest` 테스트가 실제 Supabase·AI 설정을 쓰지 않는지 (로컬 저장소, 주소·키 비어 있음)
- `platform/config/ProductionSettingsTest` 운영 설정 검사 (빠진 값·개발용 값·localhost 주소·local 저장소·개발 AI 경로·AI 키 없음, 메시지에 값이 없는지). `BackendApplicationTest`는 main이 검사를 붙이고, 운영인데 설정이 없으면 DB에 붙기 전에 멈추는지 본다

- OpenAPI는 로그인에서 채우는 `shared.domain.UserId`를 요청 파라미터에서 제외한다.

`OpenRouterPropertiesTest.java`는 PKCE 설정 바인딩·기본값·키 문자열 노출 방지를 확인한다.
