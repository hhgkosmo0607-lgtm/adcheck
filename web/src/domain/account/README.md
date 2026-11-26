# domain/account — AI 연결 상태

`ai-connection.ts`는 키 원문 없는 연결 값, 상태별 안내, 콜백 결과 문구를 정의한다. 연결 제공자·상태 판단은 이곳에서만 한다. React·API·브라우저에 의존하지 않는다. 화면 테스트 `ai-connection-page.test.ts`로 함께 확인한다.
