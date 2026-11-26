# account/adapter/out/openrouter — OpenRouter 연결

`OpenRouterOAuthClient.java`는 로그인 주소를 만들고 코드를 사용자 키로 바꾼다. `auth-url`은 로그인 화면, `base-url` 아래 `/auth/keys`는 교환 API다. 콜백 주소는 `public-base-url`로 만들고 앱 복귀 주소는 `app-return-url`로 정한다.

교환 응답·예외 원인은 로그나 화면에 넘기지 않는다. 키는 암호화 저장 뒤 서버의 AI 호출에만 쓴다. `AiConnectionFlowTest`가 실제 서비스 대신 가짜 HTTP 서버로 성공·교환 실패를 확인한다.
