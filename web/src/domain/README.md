# domain — 순수 계산과 업무 값

React·Next.js·API 호출·브라우저 API·생성 타입에 기대지 않는 계산이다.

| 폴더 | 하는 일 |
| --- | --- |
| [ad-create](ad-create) | 장르·구성·최소 장수·요청 본문·말투·옵션·예시 자료 |
| [shared](shared) | 한국어 라벨·픽셀 색 계산 |
| [product](product) | 제품 상세 정보 줄 정리·검사 |
| [home](home) | 소개 화면 광고 이미지 목록 |
| [brand](brand) | 브랜드 목록 표시(로고 또는 대표 색) |
| [page](page) | 블로그 글·상세페이지: 손으로 적은 API 타입, 종류별 라벨·내보내기, 검수 규칙 이름, 제안 치환 |

## 규칙·테스트

- domain만 가져온다. `api`와 옛 `features`·`shared`를 가져오지 않는다.
- 필요한 값 타입은 직접 정의하고, 화면의 생성 타입과 구조가 맞는지 TypeScript로 확인한다.
- `cd web && npm test`: `architecture.test.ts`와 `src/application`·`domain`·`infrastructure`·`ui` 아래의 `*.test.ts`를 node 환경에서 실행한다.
- 의존 방향과 외부 패키지 제한은 `npm run lint`로 검사한다.

`account/`는 사용자 AI 연결 상태·결과 안내를 정한다.
