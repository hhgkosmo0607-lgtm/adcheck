# domain — 글의 값과 규칙

순수 자바다. 스프링·DB·JSON을 쓰지 않고, 자기 모듈과 `shared`만 본다. record는 불변이고 바꿀 때마다 새 값을 만든다.

## 값

| 파일 | 역할 |
| --- | --- |
| `Page.java` | 글 한 편과 제작 상태(`shared.domain.JobStatus`). 상태를 바꾼 사본 만들기(`queued`·`running`·`finished`·`failed`·`edited`), 내보낼 수 있는지(`exportable`) |
| `PageKind.java` | BLOG·DETAIL. 이미지로 그리는 종류인지(`rendered`), 들어갈 수 있는 구역인지(`allows`) |
| `PageDraft.java · Section.java · Block.java` | 초안: 제목 → 구역(종류·제목·사진) → 블록(모양·글·사실 번호). 블록 바꾸기·지우기(구역이 비면 구역도 지움) |
| `SectionKind.java` | 블로그 INTRO·BODY·CLOSING, 상세 HERO·FEATURE·SPECS·HOWTO·PURCHASE, 업종 구역 FIT·SIZE·CARE(의류)·INGREDIENTS·INGREDIENT_LIST(화장품)·RAW_MATERIALS·NUTRITION(식품). 블로그는 적힌 순서가 글의 순서 (상세는 `PageCategory`). `filledByCode`(SPECS·PURCHASE는 코드가 채움), `takesPhoto`, AI가 쓴 이름 읽기(`read`), 화면 이름(`label`, API로 화면에 보낸다) |
| `BlockType.java` | TEXT·BULLET·SPEC_ROW("이름\|값")·NOTICE. AI는 표 줄을 만들 수 없다(`read`가 문단으로 바꿈) |
| `PageOptions.java` | 만들 때 고른 것: 가격 넣기·꼭 넣을 내용·말투 메모·업종(`category`, 상세만). 생성자는 칸 전부를 받는 하나뿐이고, 고르지 않은 요청은 `PageOptions.defaults()`, 업종은 `withCategory`로 정한다 |
| `PageCategory.java` | 상세페이지 업종별 구성(일반·의류·화장품·식품): 쓰는 구역과 순서, 업종 고지(화장품 공통 사용 시 주의사항·식품 소비기한 안내), 제품 업종으로 정하기(`of(ProductLine)`, 구성마다 업종을 생성자 값으로 갖는다), 화면 이름·설명(`label`·`hint`, `GET /api/pages/categories`로 화면에 보낸다) |
| `PageStage.java` | 진행 단계 WRITE·LOCK·REVIEW·RENDER와 화면에 보일 글 |
| `Fact.java · Grounds.java` | 대조할 근거: 사실 목록과 제품 정보 글(이름·가격·상세 정보·사용자가 꼭 넣으라고 적은 내용) |
| `Finding.java · Rule.java · Severity.java · PageReport.java` | 검수 결과. FAIL이 하나도 없어야 통과. 제목은 구역 순번 -1, 구역 제목은 블록 순번 -1 |
| `Dropped.java` | 뺀 글과 이유 |

## 규칙

| 파일 | 역할 |
| --- | --- |
| 숫자 읽기 | `NumberReader`·`KoreanNumbers`는 [`shared/domain/number`](../../shared/domain/number)로 옮겼다 (catalog의 값 비교와 함께 쓴다) |
| `Lexicon.java · KoreanLexicon.java` | 낱말 목록: 최상급·비교, 효능·보증, 남은 작업 메모 |
| `PageLanguage.java` | 언어에 맞는 숫자 읽기·낱말 목록 묶음. 지금은 한국어만 |
| `FactLock.java` | 사실 잠금. 블록을 빼는 사유 4가지: ① 없는 사실 번호 ② 근거 사실·제품 정보에 없는 숫자 ③ 근거 사실에 없는 최상급 ④ 주장(숫자·효능·최상급)이 있는데 근거 번호 없음. 틀린 구역 제목은 비우고 틀린 제목은 제품 이름으로 바꾼다. `dropFailed`는 검수에 걸린 곳을 뺀다 |
| `PageRules.java` | 규칙 검수 NUMBER·UNKNOWN_FACT·LEFTOVER·SUPERLATIVE·MEDICAL·FORBIDDEN·EMPTY. NUMBER는 근거 사실의 답이 하나면 `suggest`에 넣는다. `meaning`은 AI 의미 검수의 지적을 글의 자리와 잇고, 글에 없는 문장을 인용한 지적은 버린다 |
| `TermFinder.java` | 다른 곳의 낱말 목록(질병·치료 표현)을 빌리는 자리. application이 `shared.domain.wording.MedicalWords::in`을 넘긴다 |
| `PageAssembly.java` | 구역을 업종 순서로 놓고, 전성분·원재료·영양정보를 검수와 같은 코드로 옮기고, 상세 정보·구매 안내를 만들고, 사진을 대표 → 특징 순서로 붙인다 |
| `PageExport.java` | 마크다운, 블로그용 단순 HTML(h2·p·ul·li·strong), 상세페이지용 인라인 스타일 HTML |

## 주의

- 코드가 채운 구역(SPECS·PURCHASE)은 숫자·최상급·근거 번호를 보지 않는다. 작업 메모·질병 표현·금지 표현은 본다.
- 제품 이름에 든 "최고급" 같은 말은 근거 없이도 쓸 수 있다 (`Grounds.productSays`).
- 새 enum 상수를 다른 클래스에서 고르면 `EnumSpreadTest`의 기준 목록에 줄을 더해야 한다. 먼저 enum 메서드로 물을 수 있는지 본다.

## 테스트

`page/domain/FactLockTest`·`TextReviewTest`, `shared/domain/number/KoreanNumbersTest`, `PageRulesTest`, `PageAssemblyTest`. `architecture/ObjectDesignTest`가 record의 컬렉션 불변을 확인한다.

## 고른 사실·고지·이전 값·받은 글 (docs/store-flow.md 4·5장)

| 파일 | 역할 |
| --- | --- |
| `PageOptions.java` | `factCodes`(글에 쓸 사실 번호, 비면 확정 전부)·`notices`(끝에 붙일 고지, 최대 10줄·한 줄 200자)가 더해졌다. 빈 줄·같은 줄은 버린다. 예전 저장 값(칸 없음)은 빈 목록으로 읽는다 |
| `Grounds.java · RetiredValue.java` | 근거에 이전 값(`retired`: 내용과 지금 사실의 내용)과 요청한 고지(`notices`)가 더해졌다 |
| `PageAssembly.withNotices` | 고지를 `NOTICE` 블록으로 붙인다: 블로그는 마무리 구역의 끝, 상세페이지는 구매 안내 구역의 맨 앞(표 위). 그 구역이 없으면 만들고, 같은 고지는 두 번 붙이지 않는다 |
| `PageRules.java` | `RETIRED_VALUE`: 글의 숫자가 이전 값에만 있는 값이면 실패하고 지금 값을 `suggest`에 넣는다 (지금 사실·제품 정보에도 있는 값은 넘어간다. 이때는 NUMBER를 내지 않는다). 숫자 없는 이전 값은 문구가 그대로 있을 때 걸린다. `MISSING_NOTICE`: 요청한 고지가 글 어디에도 없으면 실패(자리 -1, -1). 요청한 고지를 그대로 담은 안내 블록은 사용자가 넣으라고 한 글이라 숫자·낱말 검사를 하지 않는다 |
| `TextReview.java` | 받은 글 검수: 줄바꿈과 문장 끝에서 나눠 문장마다 블록 하나인 글로 만들고(제목은 제품 이름) `PageRules`를 그대로 댄다. 근거 번호가 없으므로 숫자·최상급은 확정 사실 전체·제품 정보와 대조된다. 협찬 글이면 광고 표시 문구(`Lexicon.disclosures`)가 없을 때 `DISCLOSURE` 실패. 한도 2만 자 |
| `Lexicon.disclosures` | 광고 표시 문구: "협찬", "제공받아", "원고료", "유료 광고", "체험단", `#광고`, `[광고]`, 한 줄에 "광고"만 있는 줄 등. 문장 속의 "광고"("광고 아님")는 표시로 보지 않는다 |
