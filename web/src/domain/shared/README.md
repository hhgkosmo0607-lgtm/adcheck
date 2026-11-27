# domain/shared — 공통 순수 계산

| 파일 | 하는 일 |
| --- | --- |
| `labels.ts` | 목적·구성·단계·상태·필드·카드·버전 라벨, 목적별 구성 추천. 사진 종류 이름표는 없다 (화면에 종류를 보이지 않음) |
| `navigation.ts` | 화면에 보이는 서비스 이름(애드체크·AdCheck)·소개 문구·앱으로 설치할 때의 주색/배경색, 왼쪽 메뉴(`NAV`: 홈·만들기·내 저장소·받은 글 검수)와 아래쪽 메뉴(`ACCOUNT_NAV`: 브랜드 설정·AI 연결), 현재 위치 판단(`activeNav`: 하위 화면과 예전 주소 `/new`·`/pages`·`/products`·`/brands`도 속한 메뉴가 켜진다). `navigation.test.ts`가 검사 |
| `review-rules.ts` | 검수 규칙 이름 → 쉬운 말(`ruleLabel`). 블로그·상세 검수표(`domain/page`)와 받은 글 검수(`domain/check`)가 같이 쓴다. 서버 `Rule`과 같은 이름(RETIRED_VALUE·MISSING_NOTICE·DISCLOSURE 포함) |
| `collapse.ts` | 늘어나는 목록(브랜드·제품) 접기: 앞 몇 개 + 고른 것, 숨긴 개수 (`collapse.test.ts`) |
| `palette.ts` | RGB·hex, 흰 글자 대비 보정, 읽어 온 픽셀의 추천 색·자동 색·평균 색 계산 |
| `palette.test.ts` | 대비 보정·추천 색 거르기·자동 색·스포이트 평균 검사 |
| `notices.ts` | 서버가 코드로 정리한 곳(`ContentView.notices`)을 확인이 필요한 곳 → 뺀 카드 → 자동으로 고친 곳 → 다듬으면 좋은 문구 순서로 묶고 위치를 한국어로 쓴다 |
| `notices.test.ts` | 묶음 순서·빈 묶음 빼기·위치 이름 검사 |
| `copy-draft.ts` | 문장 원문·입력 비교, 코드 포인트 길이·태그 한도 검사, 바뀐 카드·캡션·태그 저장 값 계산 |
| `copy-draft.test.ts` | 공백·빈 값·여러 카드의 변경 차이·원문 보존·길이 경계·기존 태그 예외 검사 |

## 규칙·테스트

- 사진 읽기와 canvas 접근은 `infrastructure/browser/palette.ts`에서 포트를 통해 처리한다. 여기서는 픽셀 값만 받는다.
- React·브라우저·생성 타입을 쓰지 않는다. `cd web && npm test`로 검사한다.

`labels.ts`: 카드 역할 이름표에 비교 기준·같은 기준 대조·후기 인용·혜택 조건과 `PHOTO`(사진)를 표시한다. 카드 틀 이름표·흐름 안내에 `PHOTO_ONLY`(사진만)를 표시한다.


`labels.ts`에 혼합형(MIXED) 구성과 생활 장면(SCENE) 카드 역할의 한국어 이름, 소개·사진·정보·룩북을 섞은 구성 흐름을 둔다.

`labels.ts`: 카드 역할 이름표에 `SPEC`(상세 정보).
