# domain/ad-create — 광고 제작 계산

| 파일 | 하는 일 |
| --- | --- |
| `types.ts` | 장르·구성·목적·모드·말투·광고 옵션·브랜드 기본값의 값 타입 |
| `default-genre.ts` | 직접 선택 → 제품 → 최근 제품 순으로 장르 선택 |
| `composition.ts` | `DEFAULT_CARDS`·`recommendedCards`(서버와 같은 사실 수 기반 추천)·`photoOnlyCards`(사진 2~10장)·`GENRE_TEMPLATE`·`resolveTemplate`·`minimumCards`·`captionsPhotos`(룩북형은 사진 위에 바로 글, 서버 `TemplateType.captionsPhotos`와 같음) |
| `request.ts` | `buildAdRequest`: 이미 고른 구성·목적·배치로 요청 본문 계산 |
| `look.ts` | 말투·색·분위기 기본값, 자동과 다섯 분위기 견본 목록, 브랜드 기억값 검사·요약·색 코드 검사 |
| `options.ts` | 광고 옵션 기본값·요약·전송과 혼합형 우선 보정, 앱 배치 선택 정책 |
| `ad-example-data.ts` | 장르·구성별 가상 브랜드 문구·사진 경로, `exampleGenre` |
| `composition.test.ts` | 추천 장수의 최소·기본 상한과 사진 0·1·2·10·12장 경계 |
| `rules.test.ts` | 장르 우선순위·소개형·추천·장수·요청·말투·옵션·색 코드 검사 |
| `summary.ts` | 기존 준비 검사 결과를 받아 브랜드·제품 수·주제·구성·장수·말투/색·버튼 안내와 비활성 상태를 요약 |
| `summary.test.ts` | 준비 안내 우선순위·주제·구성별 장수·업로드 차단 검사 |
| `preparation.ts` | 구성 선택·모드별 제품 수 한도·제품별 근거와 첫 강조 특징 준비 검사 |
| `photo-guide.ts` | 장르·구성·글 배치별 촬영 안내. 앱 캡처를 먼저 판단 |
| `client-policy.test.ts` | 옵션·촬영 안내 우선순위와 입력·선택 보존 회귀 검사 |

## 규칙·테스트

- 화면·생성 API 타입을 가져오지 않는다. 함수와 값의 동작은 기존 화면과 같다.
- 주제의 INFO 구성과 모드별 목적, 앱의 분리 배치는 기존 화면에서 고른 뒤 요청 계산에 넘긴다. 목적을 임의로 덮어쓰지 않는다.
- `cd web && npm test`로 검사한다.

- 구성 예시의 구매·제품 연결 문구는 머그의 크기·색, 옷의 소재·치수처럼 확인할 정보를 구체적으로 적는다. 앱 예시와 같은 문구를 쓴다.

`creative-choice.ts`: 예시 버전·3개 방향·좋은 특징·사진/설명 우선 값과 사진 부족 검사. `creative-choice.test.ts`는 부족 자료와 요청 보존을 확인한다. `request.ts`는 선택이 있을 때만 look.creativeChoice를 넣어 예전 요청을 유지한다.

`creative-choice.ts`는 비교·후기·혜택을 더해 6개 방향을 제공한다. `evidenceError`는 모드·제품 수·현재 사실 번호·기준일·원화 금액·기간·링크·사용 확인을 검사한다. 비교 단위의 의미와 출처 내용은 자동 검증하지 않는다. `creative-choice.test.ts`는 순서 변경·후기 사용 확인·혜택 금액/날짜/조건도 검사한다.

`creative-rules.json`의 방향 표를 `creative-choice.ts`가 읽어 기본 배치·사용 장면 필요·자료 종류·주제 글 허용을 정하며 선택·자료·사진 검사가 함께 본다.

`creative-rules.json`은 방향별 기본 배치·사용 장면·자료 종류·주제 글 허용과 사진 비율(0.62·0.70·0.45)을 담는다. 웹에는 사진 비율 계산을 쓰는 곳이 없어 JSON에만 둔다. 백엔드 `CreativeRulesContractTest`가 방향·자료·사진 비율을 자바 값과 대조한다. 생성 API 타입은 가져오지 않는다.

`creative-choice.ts`의 새 예시 선택은 choice-v2로 보낸다. `creative-choice.test.ts`에서 실제 요청의 버전을 확인한다. 화면 문구·예시 카드는 그대로.

`creative-rules.json`의 `reviewQuoteMax`(120)를 `creative-choice.ts`가 내보내고 후기 입력 안내·검사에서 함께 쓴다. `creative-choice.test.ts`는 120자 허용과 121/300자 오류를 확인한다. 백엔드 계약 시험이 자바 상수와 대조한다.

`creative-rules.json`의 `comparisonCriterionMax`(30)·`comparisonUnitMax`(20)를 `creative-choice.ts`가 내보내 입력 안내와 검사에서 함께 쓴다. `creative-choice.test.ts`는 30/20자 허용과 31/21자·80/40자 거절을 확인한다. 자바 계약 시험도 두 값을 대조한다.

`creative-flow.ts`: 예시를 고르면 쓰는 카드 흐름 한 줄(서버 `CardFlow`와 같은 순서). `target-suggestions.ts`: "누구에게 보여줄까요?" 장르별 빠른 선택 문장 (제안만, 입력 기본값으로 쓰지 않음). 둘 다 `creative-flow.test.ts`에서 검사한다.

사진만 구성: `composition.ts`가 사진만 규칙을 한 곳에서 맡는다. `isPhotoOnly`(화면이 옵션을 숨길 때), `photoOnlyAllowed`·`usableTemplate`(제품 하나·직접 구성일 때만, 아니면 선택 해제 — 서버 `BriefAssembly`와 같은 규칙), `photoOnlyCards`(사진 수 = 장수, 2~10장), `compositionProblem`(사진 2장 미만이면 만들기 막기). `ad-example-data.ts`의 `exampleCopies`는 사진만 구성에 글 예시가 없어 소개형 문구를 빌린다. `rules.test.ts`가 위 규칙을 검사한다.

`creative-example-data.ts`: 혼합형 9장의 장르별 예시 문구(표지·특징·생활 장면, 상세 표, 후기, 가격·조건·구매 행동). 가상 브랜드(`ad-example-data.ts`)와 같은 제품을 쓰고 실제 광고·후기는 가져오지 않는다.

혼합형: `mixed-flow.ts`는 `AdExtras` 값, 기존 `evidenceError`를 재사용하는 후기·혜택 검사, 실제 순서·자료 추가 안내·장수 제외·자동 장수를 맡는다. `mixed-flow.test.ts`는 특징 1·3·5개 × 장면 유무 × 후기/혜택 유무 24조합, 누락 안내·자료 검사·요청을 확인한다. 특징은 근거가 있는 것 1~3장, 장면·후기는 자료가 있을 때만, 혜택이 없으면 구매 안내다. 자료를 읽기 전 특징 0개 상태는 미리보기에 0장으로 표시하고 제작은 기존 특징·근거 검사로 막는다.
`composition.ts`의 새 광고의 기본은 FASHION_LOOK, 앱은 APP_SHOWCASE, 주제 글은 INFO다. 여러 제품도 룩북형을 쓸 수 있다. `usableTemplate`은 직접 고른 값과 기본값 모두 제품 수·모드 검사에 쓴다. `request.ts`는 PHOTO_ONLY의 장수를 생략하고 혼합형의 직접 고른 장수와 look.extras를 보낸다. 기존 creativeChoice 요청 계산·검사는 호환을 위해 유지한다. `ad-example-data.ts`의 혼합형 일반 예시 문구 조회는 소개형을 빌리며 실제 혼합형 미리보기는 별도 카드 부품을 쓴다.

`mixedFlow(facts, hasScene, hasSpecs, extras, photoCount, count)`는 표지 → 특징 1(소개) → 사진 → 특징 2(정보) → 생활 장면 → 특징 3(룩북) → 상세 정보 → 후기 → 혜택 또는 구매 안내 순서다. 사진은 제품 사진 3장 이상일 때 넣으며, 부족하면 “사진이 3장 이상이면 글 없는 사진 카드가 들어가요”를 알린다. 상세 정보는 입력한 줄이 있을 때만 표로 넣는다. `creative-example-data.ts`의 `MIXED_EXAMPLES`는 같은 순서의 9장 예시와 장르별 문구를 제공한다.

`creative-choice.ts`: 사용 장면 사진이 없을 때 "실제로 쓰는 모습(생활 장면) 사진을 올려주세요. AI가 사용 장면으로 분류한 사진이 있어야 해요"로 안내한다. 사용자가 종류를 고르지 않는다.

`mixed-flow.ts`의 `REMOVAL_ORDER`는 특징 3번째 → 상세 정보 → 사진 → 특징 2번째 → 생활 장면 → 후기 순서로 카드를 뺀다. `mixedFlow`는 선택 장수와 `min`(3)·`max`(자동, 최대 9)를 돌려주고 자료가 줄면 장수를 범위 안으로 맞춘다. `request.ts`는 혼합형 선택 장수도 보낸다. `mixed-flow.test.ts`는 서버와 같은 3~9장별 카드 목록·빠진 이유·자료 감소·요청 전송을 확인한다.

`mixed-flow.ts`는 카드 이름·순서·자료를 넣는 방법 문구를 한 곳에서 정한다. `order`는 실제 순서대로 특징도 장마다 나열하며, `addable`은 선택 장수와 관계없이 부족한 자료만, `trimmed`는 장수 때문에 제외한 카드만 담는다. 혜택이 있으면 구매 안내 대신 혜택으로 끝난다. `mixed-flow.test.ts`는 순서·추가 자료·장수 제외가 섞이지 않는지도 확인한다.

`types.ts`의 CardStyle·LookValue와 `request.ts`는 look.cardStyle을 서버에 보낸다. 처음에는 AUTO이고 브랜드에 기억한 유효한 선택이 있으면 이어받는다. 모르는 기억값은 AUTO다. 자동 선택 규칙은 서버 CardStyle 한 곳에만 있다.

`ad-example-data.ts`와 `creative-example-data.ts`의 가상 예시는 사실을 담은 제목·생활에서 쓰는 순간을 담은 본문을 쓴다. 한 광고의 본문은 해요체로 맞추고 구매 안내에 이름을 반복하지 않는다. 후기 출처에도 가상 예시임을 표시한다. `ExamplesRefreshTest`가 일반 구성 문구를 백엔드 품질 검사와 대조하고 완성 광고 생성에도 같은 값을 쓴다.
`summary.ts`는 대상이 비어도 준비를 마칠 수 있게 하고 대상 요약을 “누구나”로 표시한다. `request.ts`는 빈 대상을 생략하지 않고 빈 문자열로 보내 서버가 저장된 대상과 구별하게 한다. `summary.test.ts`·`creative-choice.test.ts`에서 준비 완료·대상 표시·요청 본문을 검사한다.

`mixed-flow.ts`의 `MIXED_PHOTO_CARD_MIN_PHOTOS`는 사진 카드를 넣는 최소 사진 수와 안내 문장의 공통 기준이다. `mixed-flow.test.ts`는 이 값이 3인지, `MixedClientParityTest`는 서버 값과 같은지 확인한다.

`creative-example-data.ts`의 생활용품·패션·앱 생활 장면 제목은 서버의 해당 카드 글자 제한에 맞춘 고정 문구다. 웹·앱은 같은 문구를 쓰며 `app-3.jpg`는 사진 폴더 README에 기록한 휴대폰 목록 화면 사진을 사용한다.
