# page 모듈 설계 — 블로그 글·상세페이지

이 저장소는 Briefly(인스타 캐러셀 제작)를 그대로 옮긴 것에서 시작한다. 캐러셀은 `ad` 모듈이 계속 맡는다.
새 모듈 `page`는 같은 제품·사실 목록으로 **블로그 광고글**과 **쇼핑몰 상세페이지**를 만든다.
사실 잠금과 검수 규칙은 애드체크(`/Users/oddnoise/01vscode/A-10-INTUITION(2)/src/factlock/domain`)의 로직을 Java로 옮긴다.

언어는 한국어만 만든다. 다만 결과물에 `locale` 칸(지금은 `ko`만)을 두고, 숫자 읽기·낱말 목록은 언어별로 갈아 끼울 수 있게 인터페이스 뒤에 둔다.

## 1. 모듈 위치와 의존

- 패키지: `app.adcheck.page` (`domain`·`application`·`adapter`·`config`, 다른 모듈과 같은 계층)
- `page`는 `catalog`의 공개 조회(`catalog.application.api.ProductSheets`·`ProductSheet`)와 `shared`만 쓴다. 인스타 광고(`ad`)는 전혀 모른다. 질병·치료 표현 목록은 `shared.domain.wording.MedicalWords`, 제품 업종은 `shared.domain.ProductLine`. `page.domain`은 자기 모듈과 `shared`만 쓴다 (규칙 A1).
- `ad`·`catalog`·`publishing`·`notification`·`account`는 `page`를 모른다.
- 구조 규칙 테스트(`ArchitectureTest`·`ModuleCycleTest` 등)의 모듈 목록에 `page`를 더한다. 규칙을 느슨하게 만들지 않는다.

## 2. 도메인 (순수 Java)

```
PageKind      BLOG, DETAIL
PageStatus    shared.domain.JobStatus를 그대로 쓴다 (대기·제작 중·완료·실패)
PageDraft     title, List<Section>
Section       kind(SectionKind), heading(없을 수 있음), photoId(제품), List<Block>, sceneQuery(장면 검색어), stockPhoto(참고 이미지·출처). 사진 관련 값은 선택
SectionKind   블로그: INTRO, BODY, CLOSING
              상세: HERO, FEATURE, SPECS, HOWTO, PURCHASE
              업종별 상세: FIT, SIZE(코드), CARE (의류) / INGREDIENTS, INGREDIENT_LIST(코드) (화장품)
              식품: RAW_MATERIALS(코드), NUTRITION(코드), HOWTO(먹는 법·보관)
PageCategory  상세페이지 업종별 구성: GENERAL, CLOTHING, COSMETICS, FOOD (쓰는 구역·순서·업종 고지)
Block         type(BlockType), text, List<String> factIds
BlockType     TEXT, BULLET, SPEC_ROW(이름|값), NOTICE
Finding       rule, severity(FAIL|CHECK), sectionIndex, blockIndex, found(틀린 낱말), suggest(바꿀 값, 없을 수 있음), message
PageReport    List<Finding>, passed() = FAIL이 하나도 없음
```

### 사실 잠금 (`FactLock`) — 애드체크 `lock.py`

블록마다 아래 중 하나라도 걸리면 그 블록을 뺀다. 뺀 블록은 이유와 함께 `Dropped(text, reason)`로 남긴다.

1. `factIds`에 사실 목록에 없는 번호가 있다
2. 글의 숫자(돈·%·10 이상의 개수·규격 수치)가 근거 사실(내용+근거 문장)과 제품 가격·상세 정보 어디에도 없다
3. 최상급 낱말이 있는데 근거 사실 문장에는 그 낱말이 없다
4. 숫자·효능·최상급 같은 주장이 있는데 `factIds`가 비었다 (주장이 없는 연결 문장은 근거 없이 허용)

`SPECS` 구역과 `PURCHASE` 구역은 AI가 쓰지 않는다. 제품의 상세 정보(`ProductSpecs`)·가격·판매 링크로 코드가 채운다.

### 업종별 구성 (`PageCategory`, 2026-12-22)

상세페이지만 업종에 따라 구역과 순서가 다르다. 업종은 AI가 정하지 않는다: 만들기 요청의 `category`(셀러가 고름), 비우면 제품의 업종(`ProductSheet.Product.line`). 업종은 마지막 광고 장르(`products.genre`)로 정하며 FASHION → 의류, BEAUTY → 화장품, FOOD → 식품, 그 밖 → 일반이다. 이 기준은 서버의 `Genre`(장르마다 `ProductLine`) 한 곳에만 있고, 화면은 제품 상세의 `detailCategory`를 처음 구성으로 쓴다. 정한 업종은 `options`(jsonb)에 저장해 다시 만들기·고치기에도 같다. 업종 없이 만든 예전 글은 일반이다. 새 마이그레이션은 없다.

| 업종 | 구역 순서 | 코드가 채우는 것 |
|---|---|---|
| 일반 | HERO, FEATURE, SPECS, HOWTO, PURCHASE | 상세 정보, 구매 안내 |
| 의류 | HERO, FEATURE, FIT(핏·소재), SIZE(사이즈), SPECS, CARE(세탁·관리), PURCHASE | 상세 정보 중 항목 이름에 치수 낱말(총장·가슴·어깨·허리·소매 등)이 든 줄 → 사이즈 표, 나머지 → 상세 정보 |
| 화장품 | HERO, FEATURE, INGREDIENTS(핵심 성분), HOWTO, INGREDIENT_LIST(전성분), SPECS, PURCHASE | "전성분"으로 시작하는 확정 사실을 고치지 않고 옮김(그 사실 번호를 단다). 없으면 상세 정보의 "전성분" 줄. 둘 다 없으면 구역 없음. 화장품법 시행규칙 별표 3의 공통 사용 시 주의사항 3줄을 필수 고지에 더함 |
| 식품 | HERO, FEATURE, RAW_MATERIALS(원재료), NUTRITION(영양정보), HOWTO(먹는 법·보관), SPECS, PURCHASE | 원재료와 영양정보는 각각 확정 사실을 우선하고 없으면 상세 정보에서 옮긴다. 구매 안내에 “소비기한·보관 방법은 제품 표시를 확인해 주세요.”를 붙인다 |

- AI가 업종 구성에 없는 구역을 쓰면 FEATURE로 본다. 사실 잠금·규칙 검수는 그대로다 (코드가 채우는 구역은 다른 코드 구역처럼 사실 목록 전체와 대조).
- 코드가 채우는 구역(상세 정보·구매 안내·사이즈·전성분·원재료·영양정보)은 검수에 걸려도 AI에 다시 쓰게 하지 않고, AI가 돌려준 수정도 적용하지 않고, 자동으로 빼지도 않는다. 걸린 지적은 실패로 남아 내보내기가 막히고, 셀러가 원본(사실·상세 정보)이나 금지 표현을 고친다.
- 전성분 사실은 "전성분" 뒤에 구분자(`:` `：` `-`)가 있으면 목록이다. 구분자가 없으면 성분이 아닌 말(검사·확인·완료·공개·표기·무첨가)이 들어 있을 때만 목록에서 뺀다 ("전성분 정제수"는 목록, "전성분 검사 완료, 저자극 확인"은 아니다). 상세 정보도 같은 판별로, "전성분 검사" 같은 항목은 전성분 줄로 옮기지 않고 상세 정보에 남긴다. 만들 때와 검수할 때 같은 코드(`PageAssembly.ingredientList`)로 목록을 만든다. 검수(만들 때·고칠 때·내보낼 때)는 전성분 구역의 글이 지금 사실(고른 사실만, 없으면 상세 정보의 전성분 줄)로 만든 목록과 다르면 `RETIRED_VALUE` 실패로 잡고 지금 목록을 `suggest`로 준다. 전성분 사실이 없어졌는데 구역이 남아 있어도 실패다.
- 식품은 고른 확정 사실 중 “원재료”로 시작하는 줄과 “영양정보” 또는 “영양성분”으로 시작하는 줄을 각각 모은다. 머리말과 구분자를 포함한 원문에 해당 사실 번호를 붙이고, 여러 줄이면 사실 순서를 지킨다. 이전 사실 번호로 검수하기 위한 사본은 싣지 않는다. 구역별로 해당 사실이 없으면 같은 머리말로 시작하는 상세 정보 항목의 값을 번호 없이 옮긴다. 그 항목은 SPECS에서 빼고, 두 출처에 모두 없으면 해당 구역을 만들지 않는다. 만들기와 검수 모두 `PageAssembly.copiedBlocks`를 써서 전성분과 같은 방식으로 이전 값·누락을 잡는다.
- 식품의 HOWTO는 조리법·먹는 법·보관 방법 중 사실에서 알 수 있는 내용만 AI가 쓴다. 원재료와 영양정보, 업종 고지는 AI에 쓰지 않도록 안내한다.
- 업종 고지는 셀러 고지 뒤에 붙고 같은 문장은 한 번만 들어간다. 필수 고지라서 그 구역은 지울 수 없고, 빠지면 검수(MISSING_NOTICE)에 걸린다.
- 블로그 글은 상세페이지 구성과 고지를 적용하지 않는다 (`category`를 보내도 저장하지 않는다). 제품 업종이 식품이면 블로그와 받은 글에도 식품 표현 검수는 적용한다.

#### 일반 식품의 표현 검수

인스타 광고는 장르나 브랜드 품목이 식품일 때, 글은 상세페이지 구성이 식품이거나 제품 업종이 식품일 때 검사한다. 브랜드의 건강기능식품 분류 자체는 일반 식품 검사를 켜지 않는다.

- 공통 `MedicalWords`로 질병·치료·면역력·혈당 등을 잡는다. “면역력 강화”, “혈당 개선”도 여기에 걸린다.
- `shared.domain.wording.FoodClaims`는 건강기능식품·약으로 오인할 수 있는 대표 표현을 더 거른다. “다이어트 효과”, “살 빠지는”, “체중 감량”, “체지방 감소”, “약처럼” 등은 사실 번호가 있어도 막는다. “약 3분”처럼 대략적인 시간은 허용한다. 광고는 `FoodRules`, 글은 `PageRules`의 `MEDICAL` 실패로 남긴다. 이 목록은 대표 표현을 찾는 용도이며 법적 적합성 전체를 판정하지 않는다.

### 숫자 읽기 (`NumberReader` 인터페이스 + `KoreanNumbers`) — 애드체크 `extract.py`

(구현 위치: `shared/domain/number`. catalog의 사실 값 비교와 함께 쓰려고 옮겼다 — docs/store-flow.md)

`2백만 원`, `3만 5천 원`, `1억 2천만 원`, `30%`, `2천 석`, `1,200ml` 같은 표기를 (값, 단위)로 읽는다. 원본의 정규식 다섯 개와 테스트 사례를 옮긴다.

### 규칙 검수 (`PageRules`) — 애드체크 `review.py`

| 규칙 | 내용 | 결과 |
|---|---|---|
| NUMBER | 근거 사실과 다른 숫자. 사실 목록의 답이 하나면 `suggest`에 넣는다 | FAIL |
| UNKNOWN_FACT | 없는 사실 번호 | FAIL |
| LEFTOVER | 남은 작업 메모 (`TODO`, `[ ]`, `(확인 필요)`, `여기에 …` 등) | FAIL |
| SUPERLATIVE | 근거 없는 최상급·비교 (낱말 목록) | FAIL |
| MEDICAL | 질병·치료 표현(`MedicalWords`), 일반 식품의 기능성·의약품 오인 표현(`FoodClaims`) | FAIL |
| FORBIDDEN | 브랜드 금지 표현 | FAIL |
| EMPTY | 구역에 블록이 하나도 없음, 제목 없음 | FAIL |
| AI 의미 검수 | 숫자 없이 뜻이 사실과 다른 문장. 글에 실제로 있는 문장을 인용한 지적만 남긴다 | CHECK |

## 3. 제작 흐름 (작업 대기열, `JobKind.PAGE`)

1. 재료 읽기: `ProductSheets.sheet(user, productId)` (catalog 공개 조회)
2. 쓰기: AI 한 번 호출. 계획(타깃, 핵심 메시지, 쓸 사실 번호)과 구역·블록을 JSON으로 받는다. 단계는 `Stage.COPY`
3. 사실 잠금으로 맞지 않는 블록 빼기
4. 규칙 검수. FAIL이 있으면 걸린 블록만 한 번 다시 쓰게 하고, 그래도 걸리면 그 블록을 뺀다
5. AI 의미 검수 (`Stage.REVIEW`). 결과는 CHECK로만 붙인다
6. 상세페이지면 그리기: 구역을 HTML로 만들고 크로미움으로 폭 860px 긴 이미지를 찍은 뒤 구역 경계에서 높이 약 1,600px 안쪽으로 잘라 저장소에 올린다
7. 초안·검수 결과·이미지 경로·뺀 블록을 저장하고 상태를 완료로. AI 사용량은 `AiUsageStore`에 기록한다

사진: 상세페이지 구역에는 제품 사진을 순서대로 붙인다 (HERO는 대표 사진, FEATURE는 남은 사진을 차례로). 사진이 모자라면 사진 없이 그린다. AI 이미지 생성은 하지 않는다.

가짜 AI: 개발·테스트용 가짜 AI(`dev` 패키지의 방식)가 page 단계에도 답하게 한다.

### 블로그 이미지

- 사실 잠금과 의미 검수가 끝나면 코드가 남은 구역에 이 제품의 사진을 대표 사진부터 판매자가 정한 순서로 한 장씩 붙인다. 분석 중인 사진과 로고는 제외한다. 블로그의 `images`는 계속 빈 목록이고 제품 사진은 `photoId`와 서명 주소 `photoUrl`로 보인다.
- AI는 쓰기 응답에 구역마다 허용 목록에서 고른 영어 장면 검색어(`sceneQuery`)만 더한다. 코드가 첫 구역·도입을 제외한 본문과 맺음 중 제품 사진이 없는 곳만 검색한다. 제품명·브랜드명·본문·사실은 보내지 않는다. 장면 설명과 출처가 있는 후보에서 인물·로고·제품 관련 표현과 이미 쓴 사진을 거른다. 사진은 주장의 근거가 아니다. 구역을 옮기거나 지워 참고 이미지가 맨 앞에 오면 그 사진을 뺀다. 편집할 때 자동으로 다시 채우지 않는다.
- `pages.draft`(jsonb)의 구역에 검색어와 `stockPhoto`를 저장한다. 예전 글도 읽으며 마이그레이션은 없다. `ADCHECK_PEXELS_API_KEY`가 없으면 검색하지 않는다. 장애·후보 없음은 사진 없이 넘어간다. `backend-fake`와 통합 테스트는 저장소의 `web/public/examples/photos` 견본을 쓴다.
- [Pexels API 안내](https://www.pexels.com/api/documentation/)에 따라 웹·Markdown·HTML에 **참고 이미지 · 사진: 작가명 / Pexels**를 붙이고 이미지·작가·Pexels를 각각 사진 원문·프로필·홈에 연결한다. 기본 한도는 시간당 200회, 월 20,000회다. 서버별 시간 한도와 월 잔여량·초기화 응답 헤더, 429를 반영하고 [권장대로 검색 응답을 24시간 재사용](https://help.pexels.com/hc/en-us/articles/900006470063-What-steps-can-I-take-to-avoid-hitting-the-rate-limit)한다. `src.large`를 직접 표시하는 것은 구현 선택이다. [라이선스](https://www.pexels.com/license/)는 무료 다운로드도 허용한다.
- [API 약관 안내](https://help.pexels.com/hc/en-us/articles/900005880463-What-are-the-Terms-and-Conditions/)와 [공통 약관](https://www.pexels.com/terms-of-service/)에 따라 이미지 단독 재배포·경쟁 사진 서비스·무단 데이터 수집이나 학습에 쓰지 않는다. 광고에 상표·로고·브랜드가 보이는 사진을 쓰거나 인물·브랜드가 제품을 추천한다고 암시하면 안 된다. 사진 설명만으로 권리나 실제 장면을 확정할 수 없으므로 게시 전 판매자가 확인한다.

## 4. DB (`V30__pages.sql`)

`pages` 표: `id`, `user_id`, `brand_id`, `product_id`, `kind`, `locale`(기본 `ko`), `status`, `stage`, `title`, `options jsonb`, `draft jsonb`, `report jsonb`, `dropped jsonb`, `images jsonb`, `error`, `created_at`, `updated_at`.
사용자 분리(RLS)와 `comment on`은 기존 마이그레이션과 같은 방식으로 단다. 제품·브랜드를 지우면 함께 지워진다.

## 5. API (화면과의 약속 — 이 모양을 지킨다)

모든 경로는 로그인 사용자 기준이고, 남의 것은 404다.

| 메서드·경로 | 요청 | 응답 |
|---|---|---|
| `POST /api/products/{productId}/pages` | `{ "kind": "BLOG"\|"DETAIL", "includePrice": true, "mustInclude": "꼭 넣을 내용(선택)", "tone": "말투 메모(선택)", "category": "GENERAL"\|"CLOTHING"\|"COSMETICS"\|"FOOD"(선택, 상세만) }` | `202` `{ "id": "uuid" }` |
| `GET /api/products/{productId}/pages` | | `200` `[PageSummary]` 최신순 |
| `GET /api/pages/{id}` | | `200` `PageView` |
| `PATCH /api/pages/{id}/blocks` | `{ "sectionIndex": 0, "blockIndex": 1, "text": "고친 글" }` 또는 `{ "sectionIndex": 0, "blockIndex": 1, "remove": true }` | `200` `PageView` (규칙 검수를 다시 돌린 결과. 상세페이지는 이미지도 다시 그림) |
| `PUT /api/pages/{id}/sections/order` | `{ "order": [0, 2, 1, 3] }` (i번째 값 = 새 i번째 자리에 놓을 지금 구역 순번, 모든 구역을 한 번씩) | `200` `PageView` (검수를 다시 돌리고 상세페이지는 다시 그림). 순서가 맞지 않으면 `400` |
| `DELETE /api/pages/{id}/sections/{index}` | | `200` `PageView`. 필수 고지(NOTICE)가 든 구역·하나뿐인 구역은 `400` |
| `PUT /api/pages/{id}/sections/{index}/photo` | `{ "photoId": "uuid" }` 또는 `{ "photoId": null }`(사진 빼기) | `200` `PageView`. 블로그·상세 공통. 블로그는 참고 이미지도 빼거나 제품 사진으로 바꾼다. 다른 제품 사진 또는 블로그의 분석 중 사진은 `400` |
| `POST /api/pages/{id}/sections/{index}/stock-photo` | 본문 없음 | `200` `PageView`. 블로그의 기존 참고 이미지를 다른 사진으로 바꾼다. 대상이 아니거나 다른 후보가 없으면 `400`으로 기존 글 유지. 미완성 `409` |
| `POST /api/pages/{id}/retry` | | `202` `{ "id": "uuid" }` 실패한 것을 다시 만든다 |
| `POST /api/pages/{id}/check` | | `200` PageView. 글은 그대로 두고 지금 사실·금지 표현으로 규칙 검수를 다시 한다 (원본을 바로잡은 뒤 저장된 실패를 풀 때). AI·크레딧을 쓰지 않는다. 상세페이지는 다시 그린다. 다 만들어지지 않은 글 `409`, 남의 글 `404` |
| `GET /api/pages/{id}/export?format=md\|html` | | `200` `{ "format": "md", "content": "..." }`. 검수를 통과하지 못했으면 `409` |
| `DELETE /api/pages/{id}` | | `204` |
| `GET /api/pages/categories` | | `200` `[ { kind, label, hint } ]` 상세페이지 업종별 구성 선택지. 이름·설명은 서버(`PageCategory`) 한 곳에서 정한다 |

```
PageSummary { id, kind, status, title, passed, createdAt }
PageView {
  id, productId, kind, locale, status,          // status: QUEUED | RUNNING | DONE | FAILED (JobStatus의 이름 그대로)
  stage,                                        // 진행 단계 글 (없을 수 있음)
  title,
  sections: [ { kind, label, heading, photoUrl, photoId, stockPhoto, blocks: [ { type, text, factIds: [string] } ] } ],
  report: { passed, findings: [ { rule, severity, sectionIndex, blockIndex, found, suggest, message } ] },
  dropped: [ { text, reason } ],
  facts: [ { code, content, evidence } ],       // 근거 번호를 풀어 보여 주기 위한 사실 목록
  images: [ string ],                           // 상세페이지 이미지 주소 (순서대로). 블로그는 빈 목록
  error,                                        // 실패 문구 (없을 수 있음)
  photos: [ { id, url } ],                      // 구역에 붙일 수 있는 제품 사진 (제품 사진 순서). 블로그는 분석 중인 사진 제외
  category,                                     // 상세페이지 업종별 구성 (GENERAL | CLOTHING | COSMETICS | FOOD). 블로그는 null
  categoryLabel                                 // 구성의 화면 이름 ("의류"). 블로그는 null
}
```

각 구역의 `stockPhoto`는 사진이 없거나 제품 사진이면 `null`이다. 참고 이미지에는 `{ provider, providerPhotoId, photographer, photographerUrl, photoPageUrl, imageUrl, stock: true }`가 들어간다. 검색어는 응답에 싣지 않는다.

구역 이름(`sections[].label`, `PageCategory.sectionLabel`이 식품 HOWTO만 “먹는 법·보관”으로 바꾸고 나머지는 `SectionKind.label`)과 구성 이름·설명(`PageCategory.label`·`hint`)은 서버만 정한다. 화면은 받은 값을 쓰고, 값이 없을 때만 종류 이름을 그대로 보인다 (2026-11-30).

```
```

- 블로그 `md` 내보내기: 제목 `#`, 구역 제목 `##`, 문단, 목록, 사진과 출처 링크. `html`은 본문과 사진, 참고 이미지의 `figure`·`figcaption`·출처 링크를 함께 내보낸다. 제품 사진 주소는 화면에서 한 시간, 내보내기에서 365일 동안 유효하다.
- 상세페이지 `html` 내보내기: 자사몰에 붙이는 한 덩어리 HTML (인라인 스타일, 사진은 공개 주소).
- 구역 편집 (2026-11-29): 다 만든 글(`DONE`)만 된다 (아니면 `409`). 블록 고치기와 같이 규칙 검수를 다시 하고, AI 의미 검수 표시는 인용한 문장이 남아 있으면 새 자리로 옮겨 이어 간다. 순서는 자유롭다 (대표 구역을 맨 위에서 내리면 그리기에서 제목 머리에 붙지 않고 다른 구역처럼 그린다). 사진은 어느 구역에나 붙일 수 있고, 같은 사진을 여러 구역에 붙여도 된다.

## 6. 화면 (`web`)

- 제품 화면(`/products/[id]`)에 "블로그 글 만들기"·"상세페이지 만들기" 단추와 만든 목록
- 결과 화면(`/pages/[id]`): 진행 상태(완료까지 주기적으로 다시 읽기) → 구역·블록 보기와 고치기, 구역마다 위로·아래로·구역 지우기(필수 고지가 든 구역은 막음), 블로그와 상세페이지 모두 구역마다 사진 바꾸기·빼기, 블로그 참고 이미지 다시 고르기, 근거 번호를 누르면 사실 내용 보기, 검수표(틀린 곳으로 이동, `suggest`가 있으면 "…(으)로 고치기"), 뺀 문장과 이유, 내보내기(서식 포함 복사·`.md` 내려받기 / 이미지 내려받기·HTML 복사). 검수를 통과하지 못하면 내보내기 단추를 막고 이유를 보여 준다. 네 가지 내보내기(글 복사·서식 포함 복사·`.md`/HTML·이미지 내려받기)는 모두 먼저 `export`로 서버 재검수를 거친다. 글 복사는 `md`, 이미지 내려받기는 `html` 응답을 검수 통과 표시로만 쓰고, 통과하면 서버에서 글을 다시 읽어(`GET /api/pages/{id}`) 그 글의 평문·이미지·파일 이름을 쓴다 (다른 탭에서 고친 글이 옛 화면 그대로 복사되지 않게). 복사는 누른 순간 시작해야 하므로(사파리) 글을 약속째 넘기고, 서식 포함 복사의 평문 쪽도 검수를 통과한 뒤에야 채워진다. `409`면 단추를 막고 새 검수 결과를 다시 읽는다. 검수에 실패한 글에는 "다시 검수" 단추가 있어, 금지 표현이나 사실을 바로잡은 뒤 누르면 새 결과로 바뀐다.

## 7. 이번에 하지 않는 것

외국어, 결제·크레딧 차감, 운영자 화면, 사실 출처 칸 구조화(주소·인용을 따로 저장), 문서(PDF 등)에서 사실 뽑기, AI 이미지 생성. (구역 순서 바꾸기·지우기·사진 바꾸기는 2026-11-29에 더했다 — 5장)
