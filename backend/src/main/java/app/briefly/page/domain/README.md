# domain — 글의 값과 규칙

순수 자바다. 스프링·DB·JSON을 쓰지 않고, 자기 모듈과 `shared`만 본다. record는 불변이고 바꿀 때마다 새 값을 만든다.

## 값

| 파일 | 역할 |
| --- | --- |
| `Page.java` | 글 한 편과 제작 상태(`shared.domain.JobStatus`). 상태를 바꾼 사본 만들기(`queued`·`running`·`finished`·`failed`·`edited`), 내보낼 수 있는지(`exportable`) |
| `PageKind.java` | BLOG·DETAIL. 이미지로 그리는 종류인지(`rendered`), 들어갈 수 있는 구역인지(`allows`) |
| `PageDraft.java · Section.java · Block.java` | 초안: 제목 → 구역(종류·제목·사진) → 블록(모양·글·사실 번호). 블록 바꾸기·지우기(구역이 비면 구역도 지움) |
| `SectionKind.java` | 블로그 INTRO·BODY·CLOSING, 상세 HERO·FEATURE·SPECS·HOWTO·PURCHASE. 적힌 순서가 글의 순서. `filledByCode`(SPECS·PURCHASE는 코드가 채움), `takesPhoto`, AI가 쓴 이름 읽기(`read`) |
| `BlockType.java` | TEXT·BULLET·SPEC_ROW("이름\|값")·NOTICE. AI는 표 줄을 만들 수 없다(`read`가 문단으로 바꿈) |
| `PageOptions.java` | 만들 때 고른 것: 가격 넣기·꼭 넣을 내용·말투 메모 |
| `PageStage.java` | 진행 단계 WRITE·LOCK·REVIEW·RENDER와 화면에 보일 글 |
| `Fact.java · Grounds.java` | 대조할 근거: 사실 목록과 제품 정보 글(이름·가격·상세 정보·사용자가 꼭 넣으라고 적은 내용) |
| `Finding.java · Rule.java · Severity.java · PageReport.java` | 검수 결과. FAIL이 하나도 없어야 통과. 제목은 구역 순번 -1, 구역 제목은 블록 순번 -1 |
| `Dropped.java` | 뺀 글과 이유 |

## 규칙

| 파일 | 역할 |
| --- | --- |
| `NumberReader.java · KoreanNumbers.java` | 숫자 읽기. 정규식 다섯 개(두 덩이 금액 "3만 5천 원"·금액·퍼센트·규격 수치·개수)를 차례로 대고 값과 기본 단위로 바꾼다 (1.2L = 1,200ml). 돈·%·규격 수치는 늘 대조하고 개수는 10 이상만. 날짜·"20대"·"원단"은 읽지 않는다 |
| `Lexicon.java · KoreanLexicon.java` | 낱말 목록: 최상급·비교, 효능·보증, 남은 작업 메모 |
| `PageLanguage.java` | 언어에 맞는 숫자 읽기·낱말 목록 묶음. 지금은 한국어만 |
| `FactLock.java` | 사실 잠금. 블록을 빼는 사유 4가지: ① 없는 사실 번호 ② 근거 사실·제품 정보에 없는 숫자 ③ 근거 사실에 없는 최상급 ④ 주장(숫자·효능·최상급)이 있는데 근거 번호 없음. 틀린 구역 제목은 비우고 틀린 제목은 제품 이름으로 바꾼다. `dropFailed`는 검수에 걸린 곳을 뺀다 |
| `PageRules.java` | 규칙 검수 NUMBER·UNKNOWN_FACT·LEFTOVER·SUPERLATIVE·MEDICAL·FORBIDDEN·EMPTY. NUMBER는 근거 사실의 답이 하나면 `suggest`에 넣는다. `meaning`은 AI 의미 검수의 지적을 글의 자리와 잇고, 글에 없는 문장을 인용한 지적은 버린다 |
| `TermFinder.java` | 다른 곳의 낱말 목록(질병·치료 표현)을 빌리는 자리. application이 `ComplianceRules::medicalTerms`를 넘긴다 |
| `PageAssembly.java` | 구역을 종류 순서로 놓고, 상세 정보·구매 안내 구역을 제품 정보로 만들고, 사진을 대표 → 특징 순서로 붙인다 |
| `PageExport.java` | 마크다운, 블로그용 단순 HTML(h2·p·ul·li·strong), 상세페이지용 인라인 스타일 HTML |

## 주의

- 코드가 채운 구역(SPECS·PURCHASE)은 숫자·최상급·근거 번호를 보지 않는다. 작업 메모·질병 표현·금지 표현은 본다.
- 제품 이름에 든 "최고급" 같은 말은 근거 없이도 쓸 수 있다 (`Grounds.productSays`).
- 새 enum 상수를 다른 클래스에서 고르면 `EnumSpreadTest`의 기준 목록에 줄을 더해야 한다. 먼저 enum 메서드로 물을 수 있는지 본다.

## 테스트

`page/domain/KoreanNumbersTest`, `FactLockTest`, `PageRulesTest`, `PageAssemblyTest`. `architecture/ObjectDesignTest`가 record의 컬렉션 불변을 확인한다.
