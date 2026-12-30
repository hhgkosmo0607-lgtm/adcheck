# 내 저장소 중심 구조 — 애드체크 흐름으로 바꾸기

## 구현 상태 (2026-11-26, 서버)

서버(`backend/`)의 2~6장을 구현했다. 가짜 AI·가짜 렌더러로만 검증했고 **실제 AI는 한 번도 부르지 않았다.** 화면(1장)은 이 표에 없다.

| 설계 | 상태 | 어디에 |
|---|---|---|
| 사실 모델 (2장) | 됨 | `V32__store_flow.sql`, `catalog/domain/BrandFact`, `ProductRepository` |
| 글에는 확정만 (2장) | 됨 | `BrandService`·`CatalogForAds` (광고·블로그·상세 재료) |
| 판매 페이지 후보의 출처 저장 (2장) | 됨. 화면이 `source`를 보내야 채워진다 (아래) | `ProductController.FactInput.source` |
| 값 비교·바꾸기·되돌리기 (2장) | 됨 | `catalog/domain/FactClashes`, `catalog/application/ReviseFacts`, `FactController` |
| 이전 값이 글에 나오면 실패 (2장) | 됨 | `page/domain/PageRules` (`RETIRED_VALUE`) |
| 문서에서 사실 뽑기 (3장) | 됨. 사진·스캔 쪽은 AI가 글자를 읽는다 (2026-11-29) | `ManageDocuments`·`ReadDocument`·`DocumentJob`, `catalog/adapter/out/document`, `prompts/document/facts.md` |
| 자료 한꺼번에 넣기 (2026-11-29 추가) | 됨. 실제 Claude로 3개 제품 가격표 엑셀 확인 | `POST·GET /api/brands/{brandId}/documents`, `V33__brand_documents.sql`, `ReadDocument.readForBrand`, `catalog/domain/ProductNames`, `prompts/document/sort.md`, 화면 `store-page.tsx`의 "자료 한꺼번에 넣기" |
| 필수 고지와 고른 사실 (4장) | 됨 | `Brand.requiredNotices`, `PageOptions`, `PageAssembly.withNotices`, `PageRules` (`MISSING_NOTICE`) |
| 받은 글 검수 (5장) | 됨 | `page/domain/TextReview`, `page/application/ReviewText`, `TextReviewController` |
| API (6장) | 됨. 경로·칸 이름은 6장 그대로 | `web/src/api/openapi.json`에 반영 |

### 설계와 달라진 점

**API (화면이 알아야 하는 것)**

- **확정의 409 응답**은 다른 오류와 같은 ProblemDetail이고 거기에 `clashes`가 더해진다: `{ type, title, status: 409, detail: "안내 문구", clashes: [Clash] }`.
- **사실 저장 요청의 선택 칸 `source`** (6장에는 없던 칸): `POST /api/products/{id}/facts`에 `"source": { "kind": "PAGE"|"PHOTO"|"MANUAL", "name", "locator", "quote" }`를 보낼 수 있다 (응답의 `source`와 같은 모양, 모두 선택). 보내지 않으면 직접 입력(`MANUAL`)이다. `PAGE`인데 `name`이 없으면 제품의 판매 링크를 넣는다. `DOCUMENT`를 보내면 400. 판매 페이지 후보(`fact-suggestions`의 `source`·`quote`)를 저장할 때 이 칸에 옮겨 보내야 출처가 남는다.
- **`adopt`**: 짝이 아닌 사실을 `replaces`로 보내면 400, 새 사실이 확정 대기가 아니면 409, `replaces`가 다른 제품·남의 사실이면 404.
- **`confirm`**: 이미 확정된 사실은 200으로 그대로 돌려준다. 이전 값에 부르면 409 (되돌리기를 써야 한다). **`restore`**: 이전 값이 아니면 409.
- **문서 올리기**: 받지 않는 형식·빈 파일은 400, 30MB 초과는 413(사진과 같은 상태 코드, 안내는 "문서가 너무 커요. 30MB까지 올릴 수 있어요"). `Document.stage`는 진행 단계 글("문서의 글을 읽고 있어요" / "문서에서 사실을 찾고 있어요")이고 읽는 중이 아니면 null. `factCount`는 그 문서에서 온 사실 전부(확정 대기·확정·이전 값)를 지금 세어 준다. 실패한 문서를 다시 읽는 API는 없다 (지우고 다시 올린다).
- **검수 규칙 이름이 세 개 늘었다**: `RETIRED_VALUE`, `MISSING_NOTICE`, `DISCLOSURE`(협찬 글에 광고 표시 문구 없음, 받은 글 검수에서만). `PageView.report.findings[].rule`과 `TextReview.findings[].rule`에 나온다. `MISSING_NOTICE`와 `DISCLOSURE`는 글 전체에 대한 지적이라 `found`·`suggest`가 없고, `MISSING_NOTICE`의 자리는 `sectionIndex`·`blockIndex`가 -1, `DISCLOSURE`의 `sentence`는 null이다.
- **`DISCLOSURE`는 FAIL이다.** 원본은 확인 권장이었지만, 여기서는 `sponsored: true`로 협찬 글임을 알고 부르므로 실패로 본다. `sponsored`를 보내지 않으면 false.
- **받은 글 검수의 400**: 빈 글, 2만 자 초과, 그리고 **확정된 사실이 하나도 없는 제품** (글 만들기와 같은 조건. 사실 없이 대조하면 숫자가 모두 걸린다).
- **글 만들기의 400**: `factCodes`에 확정 대기·이전 값·없는 번호가 있을 때, `notices`가 10줄 또는 한 줄 200자를 넘을 때. `notices`는 브랜드의 `requiredNotices`에 있는 문장인지 확인하지 않는다 (보낸 그대로 붙인다).
- **고지가 붙는 자리**: 블로그는 마무리(`CLOSING`) 구역의 끝(없으면 만든다), 상세페이지는 구매 안내(`PURCHASE`) 구역의 맨 앞(제품·가격 표 위). 요청한 고지를 그대로 담은 `NOTICE` 블록은 숫자·질병 표현 검사를 하지 않는다 ("부가세 10% 별도"가 걸리지 않게). 고지 블록을 고치거나 지우면 `MISSING_NOTICE`가 난다.
- **브랜드의 `requiredNotices`**: 최대 10줄·한 줄 100자. 수정(`PUT`)에서 **보내지 않으면 저장된 값을 그대로 두고**, 빈 목록을 보내면 지운다 (기존 브랜드 설정 화면이 고지를 지우지 않게). 브랜드 목록 응답에도 나온다.
- **제품 목록의 `factCount`**는 확정된 사실만 센다 (만들기 1단계의 "확정 0개" 판단에 쓸 수 있다). 제품 조회의 `facts`에는 모든 상태가 나온다.
- **사진 크기 한도**: 스프링 multipart 한도를 문서에 맞춰 30MB로 올렸고, 사진은 서버가 15MB에서 따로 막는다 (상태 코드·문구는 그대로 413).

**동작**

- **사실 비교** — 제품 상세의 `factReview`에 값이 다른 두 행과 원문 값(`conflicts`), 확정 사실 또는 다른 대기 사실과 같은 대기 행의 ID(`matchesConfirmed`, `matchesPending`)를 담는다. 이전 값은 비교에서 뺀다. 중복 안내로 사실을 자동 삭제하지 않는다.
- **이전 값의 판단**: 글의 숫자가 이전 값에는 있고 지금 확정 사실·제품 정보에는 없을 때만 `RETIRED_VALUE`다. 숫자 없는 이전 값은 그 문구가 글에 그대로 있을 때 걸린다. 대신한 사실이 지워진 이전 값도 걸리고(`suggest` 없음), 되돌리기로 다시 확정할 수 있다.
- **문서의 위치 표시**: PDF `3쪽`, PPTX `슬라이드 2`, XLSX `시트 이름`, DOCX·TXT·MD는 `본문`. 쪽이 없는 글이 6,000자를 넘으면 `본문 1/4`처럼 나눈다 (원본은 통째로 한 쪽이라 12,000자 뒤가 잘렸다).
- **못 읽은 쪽 수**: 글이 없는 쪽(스캔 등)과, 5묶음을 넘거나 AI가 중간에 실패해 보내지 못한 쪽을 더한 값이다.
- **문서 사실의 `evidence`**는 "올린 문서에서 확인 (3쪽)"이고 인용은 `source.quote`에만 둔다 (근거 글의 숫자가 검수의 허용 숫자를 넓히지 않게).
- **AI에 받는 후보의 칸**은 문장·인용·위치 셋이다. 원본의 사실 종류(`kind`)·대상 낱말(`subject_words`)은 옮기지 않았다.
- **문서 삭제**는 그 문서에서 온 사실을 확정한 것까지 지운다. 그 사실이 다른 사실을 이전 값으로 만들었다면 그 이전 값은 남는다 (되돌리기로 살린다).
- **기존 사실의 출처**는 설계대로 기본값(`MANUAL`)이다. 예전에 판매 페이지에서 저장한 사실을 `PAGE`로 바꾸는 채우기는 하지 않았다.
- **숫자 읽기**(`NumberReader`·`KoreanNumbers`)를 `page.domain`에서 `shared/domain/number`로 옮겼다 (catalog가 page를 볼 수 없어서). 이전 값은 `catalog.application.api.ProductSheets.retiredFacts`로 page에 넘긴다 (2026-11-30부터 page는 ad를 모른다).
- **더한 의존성**: `org.apache.pdfbox:pdfbox:3.0.5` 하나. DOCX·PPTX·XLSX는 zip 안의 XML을 직접 읽는다.

### 자료 한꺼번에 넣기 (2026-11-29)

- 제품을 정하지 않고 브랜드에 문서를 올린다 (`product_id`가 빈 문서). 읽을 때 AI(`sort.md`)가 사실마다 제품 이름을 붙인다.
- 코드(`ProductNames`)가 그 이름을 브랜드의 제품과 맞춘다: 띄어쓰기·대소문자·기호를 무시하고 같으면 그 제품, 아니면 한쪽 이름이 다른 쪽에 들어 있는 제품이 하나뿐일 때만 그 제품. 맞는 제품이 없으면 새 제품을 만든다 (사실이 하나라도 남은 이름만, 문서 하나에 최대 30개). 제품 이름이 빈 사실(브랜드 전체의 말)은 버린다.
- 인용·숫자 검증과 "확정 대기"는 제품 문서와 같다. 새로 만든 제품의 가격 칸은 비어 있고, 가격은 확정 대기 사실로 들어간다.
- 문서를 지우면 모든 제품에서 그 문서의 사실이 지워지고, 새로 만든 제품은 남는다.
- 제품 하나에 올린 문서의 지시문(`facts.md`)에도 "다른 제품의 줄은 빼라"를 더했다 (가격표를 제품 하나에 올려도 섞이지 않게).
- 새 제품, 또는 가격 칸이 빈 제품은 그 제품의 가격 사실 인용에 적힌 원 단위 금액 하나로 가격 칸을 채운다 (금액이 둘 이상이면 비워 둔다).
- 이름이 같은 제품이 여럿이면 최근에 고친 제품에 넣고, 저장소 화면이 같은 이름의 제품이 있다고 알린다.

### 사진·스캔 문서 읽기 (2026-11-29)

- 사진 파일(JPG·PNG·WEBP)과, 글자가 5자 미만인 PDF 쪽(스캔, 문서 하나에 최대 10쪽)은 이미지로 읽는다. AI(`prompts/document/transcribe.md`, 사진이 붙은 `FACTS`라 이미지를 받는 제공자로 간다)가 보이는 글자를 그대로 옮겨 적고, 그 글이 보통 쪽처럼 사실 뽑기와 인용 대조를 거친다.
- 이렇게 뽑은 사실의 근거 칸은 "올린 이미지에서 읽음 (3쪽)"이다. 옮겨 적기가 틀렸을 수 있으므로 셀러가 원본을 보고 확정한다.
- 제품 문서와 브랜드에 한꺼번에 올린 문서 모두 같다.

### 실제 AI를 붙인 뒤 확인할 것

1. `prompts/document/facts.md`로 실제 문서 몇 개를 읽혀 검증 통과율(넣은 수 / 버린 수)을 본다. 위치(`locator`)를 입력 그대로 돌려주는지가 관건이다
2. 한글 PDF·표가 많은 PDF의 글 뽑기 품질 (테스트의 PDF 견본은 내장 글꼴이라 영문이다)
3. 받은 글 2만 자의 의미 검수가 요청 시간 안에 끝나는지 (요청 안에서 AI를 한 번 부른다)

웹 서비스는 그대로 두고, 쓰는 사람에게는 "내 자료를 넣어 두는 저장소가 있고, 거기서 사실을 골라 글을 만든다"로 보이게 한다.
원본 애드체크(`/Users/oddnoise/01vscode/A-10-INTUITION(2)`)의 흐름 — 자료 저장소 → 사실 목록 → 내용 구성 → 결과물·검수 — 을 지금 플랫폼 위에 올린다.

## 1. 쓰는 사람이 보는 구조

| 왼쪽 메뉴 | 주소 | 내용 |
|---|---|---|
| 홈 | `/home` | 다음 할 일, 최근 만든 것 |
| 만들기 | `/make` | 3단계: ① 제품 고르기 ② 내용 구성 ③ 결과물 |
| 내 저장소 | `/store` | 제품 목록. 제품마다 사실 목록·자료·사진·기본 정보 |
| 받은 글 검수 | `/check` | 체험단·외주가 써 온 글을 붙여 넣어 검수 |
| (아래) 브랜드 설정·계정 | | 말투, 쓰지 않을 표현, 필수 고지, 로고, AI 연결, 로그아웃 |

- **브랜드는 하나로 시작한다.** 계정에 브랜드가 없으면 화면이 "내 브랜드"를 하나 만들어 쓴다. 브랜드가 여러 개인 기존 계정은 브랜드 설정에서 고를 수 있게만 둔다. 서버 구조(브랜드 → 제품)는 그대로다.
- **앱으로 설치**: 브라우저의 "앱으로 설치"가 되게 매니페스트를 맞춘다 (독립 창, 시작 주소 `/home`).

### 만들기 3단계

1. **제품 고르기**: 저장소의 제품 중 하나. 확정된 사실이 0개면 저장소로 보낸다.
2. **내용 구성**: 만들 결과물(인스타 광고·블로그 글·상세페이지, 여러 개 가능) / 넣을 사실(확정된 사실에 체크, 기본은 모두) / 필수 고지(브랜드 설정의 고지에 체크, 기본은 모두) / 꼭 넣을 내용(글) / 가격 넣기 / 말투 메모.
3. **결과물**: 고른 종류가 탭으로 나란히. 탭마다 진행 상태 → 본문·검수표·내보내기 (지금의 결과 화면 조각을 그대로 쓴다).

인스타 광고는 기존 광고 제작 흐름(`/new`)이 사실 고르기를 따로 가지고 있다. 이번에는 2단계에서 인스타를 고르면 제품이 선택된 채로 기존 흐름으로 넘긴다 (블로그·상세와 같은 탭에 넣는 것은 다음 일).

## 2. 사실 모델 (서버)

`brand_facts`에 칸을 더한다 (새 마이그레이션, 기존 줄은 기본값으로 채움).

| 칸 | 값 | 뜻 |
|---|---|---|
| `status` | `CONFIRMED`(기본) · `PENDING` · `RETIRED` | 확정 / 확정 대기 / 이전 값 |
| `source_kind` | `MANUAL`(기본) · `PAGE` · `PHOTO` · `DOCUMENT` | 직접 입력 / 판매 페이지 / 사진 / 문서 |
| `source_name` | 글 | 문서 이름 또는 판매 페이지 주소 |
| `source_locator` | 글 | `3쪽`, `슬라이드 2` 같은 위치 |
| `quote` | 글 | 원문 인용 |
| `document_id` | 문서 참조 | 문서를 지우면 그 문서에서 온 사실도 지워진다 |
| `replaced_by` | 사실 참조 | 이 값을 대신한 새 사실 (이전 값일 때) |

- **글에는 `CONFIRMED`만 들어간다.** 광고·블로그·상세가 읽는 사실 목록(`CatalogForAds`)에서 나머지를 뺀다.
- 판매 페이지에서 고른 후보는 지금처럼 바로 확정으로 저장하되 `source_kind`·`quote`·`source_name`을 채운다.
- **이전 값이 글에 나오면 검수 실패**: page 검수와 받은 글 검수에 규칙 `RETIRED_VALUE`를 더한다 (지금 값을 `suggest`로).

### 값이 다른 사실 비교 — 애드체크 `clash.py`·`catalog.py`

같은 제품 안에서 숫자 하나를 읽어 기본 단위로 바꾸고, 속성과 대상이 같은지 확인한다. 대상이 생략됐거나 제품명 또는 그 일부면 제품 자체로 본다. 한 낱말로 쓴 호칭도 부품·조건 목록에 없으면 제품 자체로 본다. 무게와 중량은 함께 보지만 본체와 뚜껑, 가로와 세로, 정가와 할인가는 구분한다. 범위와 복합 규격은 추측하지 않는다. 확정끼리도 값이 다르면 두 행에 경고한다. 확정 대기와 확정의 값이 다르면 일반 확정 대신 다음 선택지를 보여 준다.

- **새 값으로 바꾸기**를 누르면 새 사실을 확정하고 옛 사실은 이전 값으로 남긴다(`replaced_by` 채움).
- **버리기**를 누르면 새 사실만 지운다.
- **서로 다른 거예요, 둘 다 확정**을 누르면 지금 값을 유지하고 새 사실도 확정한다. 별도 예외를 저장하지 않아 확정 목록에는 값 차이가 계속 표시된다.

이전 값에서 되돌리기를 누르면 이전 값은 다시 확정되고 대신했던 사실은 확정 대기로 돌아간다.

## 3. 자료 — 문서에서 사실 뽑기 (애드체크 `documents.py`·`doc_text.py`)

- 받는 형식: PDF, DOCX, PPTX, XLSX, TXT, MD. 30MB까지. 원본은 사용자 저장 공간에 둔다.
- 작업 대기열(`JobKind.DOCUMENT`)에서: 쪽별 글 뽑기(위치 표시 붙임) → 12,000자씩 최대 5묶음으로 AI에 보내 사실 후보(문장·인용·위치)를 받음(`Stage.FACTS`) → **인용이 그 쪽 원문에 실제로 있고(띄어쓰기 무시), 문장의 숫자가 모두 인용 안에 있는 것만** 남김 → `PENDING`으로 저장. 못 읽은 쪽 수를 남긴다.
- 이미 있는 사실과 내용이 같은 후보는 버린다.

## 4. 필수 고지와 고른 사실 (page 모듈)

- 브랜드에 `required_notices`(글 목록)를 둔다. 예: "개인차가 있을 수 있어요", "부가세 별도".
- 블로그·상세 만들기 요청에 `factCodes`(고른 사실 번호, 비면 확정 전부)와 `notices`(넣을 고지)를 받는다. AI에는 고른 사실만 준다. 고지는 AI가 쓰지 않고 코드가 마지막 구역에 `NOTICE` 블록으로 붙인다.
- 검수 규칙 `MISSING_NOTICE`: 요청한 고지가 글에 없으면 실패 (사용자가 그 블록을 지웠을 때).

## 5. 받은 글 검수 (애드체크의 체험단 글 검수)

글을 붙여 넣으면 문장으로 나눠 고른 제품의 확정 사실과 대조한다. 저장하지 않는다.

- 규칙: 자료와 다른 숫자(바꿀 값 제안), 이전 값, 근거 없는 최상급, 질병 표현, 쓰지 않을 표현, 남은 작업 메모, 광고 표시 문구 없음(협찬 글일 때: "광고", "협찬", "제공받아" 등) — page 검수 규칙을 그대로 쓴다.
- AI 의미 검수(`Stage.REVIEW`)는 확인 권장으로만.
- 결과에서 "수정 안내 복사"로 글쓴이에게 보낼 안내문을 만든다 (화면에서 조립).

## 6. API (화면과의 약속 — 이 모양을 지킨다)

기존 응답의 사실에 칸이 더해진다. 기존 칸은 그대로다.

```
Fact { id, code, content, evidence, status, source: { kind, name, locator, quote }, replacedBy }
```

| 메서드·경로 | 요청 | 응답 |
|---|---|---|
| `GET /api/products/{id}` (기존) | | 기존 그대로. `facts`에 모든 상태가 위 모양으로 나온다 |
| `POST /api/products/{id}/facts` (기존) | `{ content, evidence }` | 기존 그대로 (확정·직접 입력으로 저장) |
| `POST /api/facts/{factId}/confirm` | 선택 쿼리 `keepBoth=true` | `200` `Fact`. 일반 확정은 값이 다르면 `409`와 `{ clashes: [Clash] }`. 둘 다 확정은 이번 요청에서만 값 비교를 생략한다. |
| `GET /api/products/{id}/fact-clashes` | | `200` `[Clash]` |
| `POST /api/facts/{factId}/adopt` | `{ "replaces": "옛 사실 id" }` | `200` `{ adopted: Fact, retired: Fact }` |
| `POST /api/facts/{factId}/restore` | | `200` `Fact` (이전 값 → 확정) |
| `DELETE` 사실 (기존 경로) | | 확정 대기를 버릴 때도 이것을 쓴다 |
| `POST /api/products/{id}/documents` | multipart `file` | `202` `{ id }` |
| `GET /api/products/{id}/documents` | | `200` `[Document]` 최신순 |
| `DELETE /api/documents/{id}` | | `204` (그 문서에서 온 사실도 지움) |
| `POST /api/products/{id}/pages` (기존) | 기존 + `"factCodes": ["fact_01"]`, `"notices": ["부가세 별도"]` (둘 다 선택) | 기존 그대로 |
| `POST /api/products/{id}/text-reviews` | `{ "text": "...", "sponsored": true }` | `200` `TextReview` |
| 브랜드 조회·수정 (기존) | 기존 + `requiredNotices: [string]` | 기존 + `requiredNotices` |

```
Clash    { pending: Fact, current: Fact, unit, pendingValue, currentValue }
Document { id, name, status, stage, factCount, unreadPages, error, createdAt }   // status: QUEUED | RUNNING | DONE | FAILED
TextReview { passed, findings: [ { rule, severity, sentence, found, suggest, message } ] }
```

## 7. 이번에 하지 않는 것

인스타 광고를 블로그·상세와 같은 결과 탭에 넣기, 타깃을 따로 저장해 두고 고르기(애드체크의 타깃 6개), 가이드라인 엑셀 올리기, 스캔 문서(글자 인식), 결제.
