# prompts — AI 지시문

단계별 AI 지시문(시스템 프롬프트). 기본 `v2/`와 비교 기준 `v1/` 폴더에 단계 이름으로 둔다. 조립은 `ad/adapter/out/ai/PromptAssembler`, 장점 찾기(`facts.md`)는 `catalog/adapter/out/ai/FactPrompts`.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `v1/brief.md` | 요청 문장 → 브리프 값 |
| `v1/plan.md` | 기획 (카드별 역할·각도, 표지 훅 유형, 가운데 카드 반복 줄이기) |
| `v1/copy.md` | 카피 (칸 문장·캡션·해시태그, 반드시 지킬 규칙, 표지는 기획의 훅 유형으로, 다른 유형의 표지 안 최대 2개도 함께 출력) |
| `v1/review.md` | 법규 검수 (카드·캡션·해시태그). 품목 분류가 화장품이면 화장품법 추가 기준 |
| `v1/fix.md` | 검수에 걸린 칸만 고치기 |
| `v1/shorten.md` | 글자 수 넘친 칸 줄이기 |
| `v1/photo.md` | 사진 고르기 (사진마다 종류를 붙이고, 표지는 사용 장면 먼저, 같은 종류만 몰리지 않게) |
| `v1/design.md` | 카드 디자인 (HTML·CSS). 글자 자리 규칙·사진(사진 카드는 사진 크게, 사진 위 글 모양은 그늘·흰 상자·외곽선·말풍선·조용한 글 중 하나로 통일)·광고 옵션 따르기·좋은 캐러셀 방향 |
| `v1/facts.md` | 판매 페이지·사진에서 장점 후보 |
| `v1/genre-fashion.md · genre-goods.md · genre-app.md · genre-beauty.md · genre-food.md` | 장르별 광고 원칙 (카피 지시문에 끼워 넣음) |

## 규칙·주의

- 고치면 서버 재시작 (처음 읽을 때 캐시)
- 품질 기준을 설명하는 나쁜 예·좋은 예는 같은 사실만 쓰고, 예시의 제품·특징을 실제 입력에 옮기지 않는다
- 크게 바꿀 때는 새 버전 폴더를 만들고 테스트 묶음으로 비교한 뒤 바꾼다 (설계서 8장)

- `v1/copy.md`에 AI 티 나는 말 피하기를 두고, 같은 지시문을 쓰는 카드 다시 쓰기와 `v1/fix.md`에서도 상투어·권유·끝맺음 반복을 피하게 한다.

## v2

기본 지시문은 `v2/`다. `adcheck.prompts.version=v1|v2`로 고르며 PromptAssembler와 FactPrompts가 같은 설정을 쓴다. v1도 공통 캡션·검수 기준을 따른다. [v2](v2/README.md)의 시스템 지시문은 비교 허용 범위와 사진 배치 규칙을 안내한다. [directions](v2/directions/README.md)의 6개 파일은 choice-v2 기획·카피·검수·디자인 지시다. choice-v1은 기존 방향 문자열·카드 명세를 유지한다.

`v1/caption-only.md`·`v2/caption-only.md`: 사진만 구성 전용 캡션·해시태그 작성 지시문. 기획·카드 문안·다른 표지 안은 만들지 않는다. 비교 설정 v1에서도 이 구성이 작동하도록 같은 파일을 둔다.

v1/reviews.md·v2/reviews.md는 후기 후보 추출 JSON을 정의한다. v2/mixed.md는 모든 혼합형 광고의 역할·자료 보존 공통 규칙이다. 특징 카드는 카드 틀 규격에 표시된 사실 하나만 쓴다.

v1/brief.md·v2/brief.md는 혼합형을 요청 추출의 허용 틀에 포함한다.

`v1/design.md`·`v2/design.md`의 채울 자리 목록에는 장 번호 `page`("3 / 8")가 없다. 고정 지시문 파일(`test/resources/prompts-golden*`)도 같은 규칙을 따른다.

`v1/specs.md`·`v2/specs.md`: 판매 페이지 원문의 상세 정보 쌍만 반환. 추정·요약·번역·잘라 쓰기 금지. 없으면 빈 lines.

`review.md`는 법 위반·소비자 오인이 확실한 수치·효능·구체적 사실 불일치를 지적한다. 일반 품목의 감상·스타일링·사실에서 자연스럽게 따라오는 이점과 사실 번호 누락 자체는 지적하지 않는다. 화장품 추가 기준은 그대로 적용한다. v1·v2 검수 기준과 지시문 고정 파일을 함께 맞춘다.

`v1/copy.md`·`v2/copy.md`·`v2/mixed.md`·두 버전의 `fix.md`는 캡션을 구체적인 장면이나 사실로 시작하고 본문 1~2단락·조건부 목록·구매 안내 한 줄로 짧게 쓴다. 같은 명사구는 두 번까지, 권유는 전체에서 한 번이며 공유·저장 마무리는 쓰지 않는다. 필수 표시·해시태그를 보존하고 같은 사실 범위의 캡션 나쁜 예·좋은 예를 제공한다.

`v1/design.md`·`v2/design.md`의 글꼴은 Pretendard가 기본이고, "카드 분위기"가 있으면 그 제목 글꼴(Noto Serif KR·Black Han Sans·Jua·Gowun Batang)을 제목에만 쓴다. 분위기의 색·장식은 참고이고, 사진 크기·글 배치는 광고 옵션·규칙을 따른다.

## page — 블로그 글·상세페이지

[`page/`](page)는 버전 폴더 없이 한 벌이다. 조립은 `page/adapter/out/ai/PagePrompts`.

| 파일 | 역할 |
| --- | --- |
| `page/blog.md` | 블로그 광고글 쓰기 (계획 → INTRO·BODY·CLOSING 구역과 블록, 블록마다 사실 번호) |
| `page/detail.md` | 상세페이지 글 쓰기 (HERO·FEATURE·HOWTO. 상세 정보·구매 안내는 서버가 채움) |
| `page/repair.md` | 규칙 검수에 걸린 블록만 다시 쓰기 |
| `page/review.md` | AI 의미 검수: 숫자 없이 뜻이 사실과 다른 문장을 글에서 그대로 인용해 지적 |

네 지시문 모두 한국어 결과를 내게 하고, 사실 목록에 없는 숫자·효능·최상급을 금지한다. 출력 JSON 모양을 바꾸면 `PageWriter`의 DTO와 테스트의 가짜 AI(`support/DemoPageAi`)를 함께 고친다.

[`document/`](document/README.md): 자료 문서에서 사실 후보 뽑기 지시문 (`facts.md`). 조립은 `catalog/adapter/out/ai/DocumentFactExtractor`.
