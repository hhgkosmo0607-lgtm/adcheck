# adapter/out/render — 카드 이미지

카피 결과를 카드 HTML로 만들고 Playwright 크로미움으로 찍어 1080×1350(4:5) JPEG로 만든다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `CardRenderer.java` | CardPainter 구현. card.css 읽기, 두 그리기에 위임, 동기화와 닫기, 기존 fills 호출 유지 |
| `Chromium.java` | 크로미움 시작·다시 시작·닫기, 카드 크기(`LayoutSpec`) 컨텍스트, 기본 글꼴과 /fonts/*.woff2·파일 응답 |
| `CardFiles.java` | 그리기마다 로고·제품별 배경·사진·HTML 파일 등록과 주소 만들기 (배경 선택은 `CopyResult.backdropCard`) |
| `TemplatePainter.java` | Palette·LayoutChoice·PlacementPolicy로 기본 틀 배치·색·사진 자리 선택, PhotoFit으로 제품이 기본 칸에 안 들어가면 사진 칸 늘리기, 글 자동 맞춤 뒤 제품이 잘리지 않게 사진 넣기, 넘치면 위아래 분할·기본 배치·사진 없이 다시 그리기. 테스트용 지정은 인자로 받음 |
| `PhotoSize.java` | 사진 파일 머리에서 가로·세로 크기를 읽어 제품 위치와 함께 `PhotoShape`로 (못 읽으면 0×0) |
| `DesignPainter.java` | AI 디자인 그리기와 카드별 검사 인자·결과 만들기 |
| `DesignLimits.java` | AI 디자인의 최소 글자 크기·여백·색 대비·사진 넓이 기준 |
| `CardFills.java` | 카드 역할별 채울 자리 값과 쓸 수 있는 자리 이름 (구매 안내 제품·가격은 `CardRole.carriesProduct`, 순번은 `CardRole.numbered`) |
| `PageScripts.java` | 글꼴과 이미지 기다리기·글 자동 맞춤(`FIT`)·사진 칸 크기 재기·나눈 칸 사진 몫 범위 지키기(`PHOTO_SHARE`, 글 칸 최대·최소 몫을 바꿈)·좌우 글 칸을 줄바꿈된 글 폭까지 좁히기(`HUG`)·자르기/전체 보이기와 흐린 채움 넣기(`PHOTO_FIT`)·룩북 글 자리의 밝기와 대비에 따른 가장자리 그늘(`CAPTION_CONTRAST`)·글 넘침 검사 스크립트 |
| `LengthCheck.java` | 카드 수와 칸별 최대 글자 수 검사 |
| `CardHtml.java` | 기본 틀 카드 한 장의 HTML. 틀에 따라 혼합형·사진만으로 보내고 나머지를 만든다. `PhotoPlacement`를 클래스로 옮긴다: 위 사진·아래 글(`split`), 좌우(`split side`), 꽉 채우고 띠 위에 글(`full-bleed`, 위 띠는 `band-top`), 사진 위 글(`s-*`), 그늘(`shade`). 가격 빼기면 구매 안내에서 가격을 빼고, 누끼 사진은 밝은 단색 위에 통째로. 표지·구매 안내(`CardRole.fixedLayout`)는 늘 진한 색과 로고 |
| `MixedCardHtml.java` | 혼합형 카드 한 장의 HTML. 역할별 칸(후기 따옴표·출처, 혜택 가격·기간·조건, 상세 표와 `denseSpecs`, 구매 안내 제품) |
| `MinimalCardHtml.java` | 사진만 구성의 카드 한 장의 HTML |
| `CardPage.java` | 카드 HTML 공통 조립: 문서 머리(card.css, 색 변수, 배치 규격 CSS 변수 `LAYOUT_VARIABLES`)와 이스케이프한 글 칸 |
| `PhotoPalette.java` | 표지 사진에서 자동 카드 색 뽑기 (사진만 띄운 페이지의 캔버스) |
| `DesignHtml.java` | AI 디자인을 그릴 페이지로 감싸기(스크립트·이벤트·외부 주소 제거, CSP, Pretendard와 분위기 제목 글꼴 4개 `@font-face`), 문장 채우기·검사 스크립트를 render 자원에서 클래스 초기화 때 한 번 읽기 |

## 두 가지 그리기

- **기본 틀** `CardRenderer.render()` → `TemplatePainter.render()`: `card.css`의 정해진 배치. AI 디자인을 끄거나 디자인이 검사를 통과하지 못했을 때
- **AI 디자인** `CardRenderer.renderDesigned()` → `DesignPainter.renderDesigned()`: AI가 짠 HTML·CSS에 검수를 통과한 문장을 그대로 채운다. 카드마다 검사해서 걸리면 고칠 점을 돌려준다
  - 글자는 `data-slot`(title·subtitle·body)과 `data-fill`(brand·num·page, 구매 안내의 product·price·link) 자리에만. AI가 직접 쓴 글자(CSS `content` 포함)는 실패 → 검수를 거치지 않은 글이 광고에 들어가지 않게
  - 실패 조건: 사진 카드에서 사진이 카드의 60% 미만('사진과 글 따로'·화면 캡처·누끼는 제외), 빠진 문장, 구매 안내에 제품명·가격 없음, 글자 넘침·잘림·카드 가장자리 24px 밖, 글끼리 겹침, 너무 작은 글자(제목 44px·본문 34px·채울 자리 20px 미만), 화면 캡처 위의 글, 사진 없는 카드의 사진 자리, 사진을 어둡게 하기(그늘·`filter: brightness`·반투명 어두운 덮개, 구매 안내·혜택 조건 카드는 허용), 사진 둘레 빈 띠(`object-fit: contain`, 화면 캡처·누끼는 허용)
  - AI가 쓴 페이지는 우리 주소(`render.adcheck.local`) 말고는 요청할 수 없다 (요청 가로채기 + CSP)
  - 순번(`num`)은 장점·지식 카드에만 준다 (표지·구매 안내에 "01"이 찍히지 않게). 브랜드명·순번은 흐리게 둬도 된다
  - 화면 캡처 광고(앱)는 표지 사진을 배경 질감(`data-backdrop`)으로 주지 않는다 (캡처 속 글자가 광고 글 뒤로 비친다)
  - 글자와 바탕의 색 대비가 3:1보다 작으면 실패 (밝은 바탕에 흰 글자 같은 것, 10/15 실제 AI 시험에서 발견). 사진·배경 사진·그러데이션 위의 글은 바탕 색을 알 수 없어 보지 않는다. 브랜드명·순번은 흐려도 된다
  - 광고 옵션은 지시문으로 넘기고 검사도 맞춘다: '글 배치: 따로'면 사진 위의 글은 실패, 가격 빼기면 `price` 자리를 쓸 수 없다(필수도 아님)
  - AI가 `#canvas .card-3`처럼 띄어 쓴 카드 선택자는 `#canvas.card-3`으로 고쳐서 쓴다 (클래스가 `#canvas` 자체에 붙어 있다)

## 규칙·주의

- 기본 틀의 디자인(CSS)은 [`resources/render/card.css`](../../../../../../../resources/render)에 있다. AI 디자인은 광고마다 AI가 짠 CSS를 쓰고 글꼴만 같이 쓴다
- 배치 규격(카드 크기·여백·띠 높이·나눈 글 칸 몫·옆 상자 너비)은 `ad/domain/render/LayoutSpec` 한 곳에서 정한다. card.css는 숫자 대신 `CardPage`가 `:root`에 넣는 CSS 변수(`--card-w`·`--band-h`·`--top-panel-min` 등)를 읽어, 배치를 고를 때의 값과 그린 값이 같다
- 사진과 글 자리는 `ad/domain/render/PlacementPolicy` 한 곳에서 고른다. 기본(글 배치 자동)은 사진 칸과 글 칸을 나눠 글이 사진을 가리지 않는다
  - 보통·가로 사진: 위 사진 칸 + 아래 글 칸. 글 칸은 글 양에 맞춰 카드 높이의 22~45%로 줄고 나머지는 사진 칸. 다만 사진 칸은 사진을 가로에 맞춘 높이까지만 커진다 (`PhotoFit.room`, 그보다 높으면 확대돼 좌우 끝이 잘린다. 제품 위치와 상관없이). 세로로 긴 사진(높이 ÷ 너비 1.45 넘음, 2:3·9:16): 왼쪽 사진 칸 + 오른쪽 글 칸(줄바꿈된 가장 긴 줄 폭에 맞춰 너비 30~50%, `HUG`). 좌우에서 넘치면 위아래로 다시 그린다. 사진은 글 칸이 정해진 뒤 실제 사진 칸 크기로 자른다
  - 제품 위치를 알면 꽉 채워 잘랐을 때 제품 넓이가 25% 넘게 잘리는지 본다. 크게 잘리면 사진 칸을 늘리고(위아래 65·70%, 좌우 55·62·70%), 그래도 안 되면 반대쪽으로 나눈다 (세로로 긴 제품은 좌우, 가로로 넓은 제품은 위아래). 꽉 채우는 표지·장면·옆 글도 제품이 크게 잘리면 나눈다. 칸을 늘려 글이 넘치면 기본 크기로 다시 그린다. 제품이 들어가야 하는 몫이 사진 모양 한도보다 크면 제품 쪽을 따른다
  - 표지·생활 장면만 사진을 꽉 채우고, 아래로 갈수록 카드 색으로 진해지는 띠 위 아래쪽에 글을 쓴다 (글 뒤가 단색이라 대비가 지켜진다)
  - 제품 위치를 알면 띠가 제품을 가리는지 본다 (띠는 카드 위·아래 38%). 제품 높이의 25% 넘게 가리면 띠를 위로(`band-top`), 위로 옮겨도 가리면 나눈다 (세로로 긴 사진은 좌우)
  - 룩북형 사진 카드는 표지까지 사진을 꽉 채우고 글을 바로 얹는다(`caption`, 제품이 아래면 `caption-top`). 카드 색 띠·글 상자·나눈 글 칸 없이 글 쪽 가장자리에서 진해지는 그라데이션(`.veil`, 기본 40%, 글 자리의 사진 밝기에 따라 최대 65%·대비 4.5:1)과 글자 그림자만 쓴다. 제품이 안 들어가도 나누지 않고 흐린 띠 없이 꽉 채운다
  - 구매 안내·혜택 조건(`CardRole.purchaseInfo`)은 사진 전체에 그늘(`shade`)을 깔고 글. 사진을 뚜렷이 어둡게 하는 카드는 이것뿐
  - 사용자가 '사진 위'를 고르면 사진 전체 위에 글 모양(`s-*`)으로, '따로'를 고르면 표지도 나눈다. 화면 캡처·누끼·예시에서 고른 배치(위아래만)는 각자 배치
  - 혼합형 특징 카드는 모양이 섞인다: 첫 특징은 나눈 칸(아래 내용), 사진 자리가 없는 특징은 글만 가운데(`.mixed-benefit.no-photo`), 세 번째 특징은 장면처럼 사진 꽉·띠 위 글(`PlacementPolicy.choose`에 역할 차례를 넘겨 고름, `.mixed-benefit.full-bleed`). 사진 카드(`CardRole.PHOTO`)는 글 없이 사진만 그린다.
  - 혼합형의 장점 카드는 글 양에 맞춰 글 칸 30~46%·나머지 사진으로 조절한다. 가로로 넓은 사진도 사진 칸을 글에 맞춰 늘리고, 사진이 칸보다 많이 넓으면(`LayoutSpec.WIDE_FILL` 배) 키워 자르지 않고 사진 전체를 보이며 위아래는 같은 사진을 흐리게 깐다(`PageScripts.WIDE_FILL`, `.photo-fill`). 다른 역할의 칸 비율은 정해져 있다: 표지·장면은 꽉 채우고 띠 위에 글(제품 반대쪽 띠, 양쪽 다 가리면 위아래 분리), 나머지는 위 사진·아래 글 (좌우 분할 없음)
- 사진 칸은 빈 띠 없이 꽉 채워 자른다(`object-fit: cover`). 사진 크기는 `PhotoSize`가 파일 머리에서 읽는다
- 제품 위치(`RenderInput.Image.focus`, 0~1 박스)가 있으면 글 맞춤 뒤 실제 사진 칸 크기를 재서 넣는다 (`PhotoFit.fit`). 제품과 여백이 들어가면 꽉 채워 자르되 제품 가운데를 글 없는 쪽에 둔다 (위아래 칸은 가운데보다 조금 위, 좌우 칸은 조금 왼쪽, 아래 띠·그늘·룩북 아래 글은 위쪽, 위 띠·룩북 위 글은 아래쪽, 옆 글은 반대쪽). 둘레 여백(7%)은 들어가는 만큼만 두고 사진 끝에서 멈추며, 제품이 칸보다 크면 제품이 칸을 다 덮게 자른다. 칸을 채우는 배율보다 더 확대하지 않는다. 꽉 채우는 카드(띠·옆 글·룩북·사진 위·그늘)는 늘 꽉 채운다. 나눈 사진 칸에서 제품이 25% 넘게 잘릴 때 사진 전체를 보이고(`contain`) 빈 곳은 같은 사진을 흐리게 키운 복사본(`.photo-fill`)으로 채운다. 위치가 없는 사진은 CSS 기본(가운데, 꽉 채운 카드는 위쪽 28%). 나눈 칸에서는 위 사진 모양 한도 덕에 확대가 가장 적고, 꼭 잘라야 하면 나눈 방향과 다른 쪽(위아래 분할이면 위아래 배경)이 잘린다
- 글 자동 맞춤: 그리고 나서 넘치는 `.fit` 칸은 글자를 5%씩 줄인다. 제목은 원래 크기의 70%까지, 본문·부제는 1차로 max(34px, 원래 크기×75%)까지 줄인다. 그래도 넘치면 2차로 max(18px, 원래 크기×55%)까지 줄인다. 기타 글은 원래 크기의 75%·24px 중 큰 값까지 줄이되 원래 크기를 넘지 않는다. 그래도 넘치면 넘침 검사가 잡는다. 나눈 글 칸(`panel fit`)은 칸 전체도 맞춘다
- 기본 틀은 광고 시드(`layoutSeed`)와 틀 이름으로 사진 글 모양을 한 번 골라 '사진 위' 카드에 같이 쓴다. 고치거나 되돌려도 시드가 같으면 모양도 같다
  - `s-shadow`: 흰 굵은 글씨 + 짙은 글자 그림자 여러 겹 (기본, 사진은 그대로)
  - `s-box`: 밝은 네모 상자 + 진한 글씨, 얇은 테두리
  - `s-outline`: 굵은 흰 글씨 + 검은 외곽선
  - `s-bubble`: 제목 아래 흰 말풍선에 부제·본문, 작은 꼬리
  - `s-quiet`: 작은 흰 글씨, 글자 그림자로 대비 (그늘 없음)
- 룩북형은 `quiet`·`outline`·`shadow`(색 상자 없음), 제품 소개형·정보형은 5가지 모두, 서비스 소개형은 `shadow`를 고른다
- 모양 클래스는 '사진 위'(`PhotoPlacement.OVERLAY`) 카드에만 붙는다. AI 디자인은 이 선택을 쓰지 않는다
- 최대 글자 수는 틀(`TemplateType`)이 정한다. 짧은 글은 짧은 줄로 보이고, 최대 길이 문장은 필요한 만큼 줄을 늘리거나 자동 맞춤으로 줄인다. `.fit`으로 넘침을 검사한다
- 표지 사진(없으면 첫 사진)으로 자동 색을 정한다. 한 제품 광고와 공통 카드는 이 사진을 흐린 배경으로도 쓴다 (카드 사진 바꾸기)
- 여러 제품의 제품 카드는 같은 제품 카드의 사진만 흐린 배경으로 쓴다. 그 제품 사진이 없으면 기본 바탕을 쓴다. 기본 틀과 AI 디자인에 같이 적용한다.
- AI로 제품 이미지를 만들지 않는다 (사용자가 올린 실제 사진만)
- 제품 없는 주제나 여러 제품의 마지막 카드에는 빈 단일 제품·가격 상자를 만들지 않는다 (`CardHtml`).

## 테스트

- `ad/adapter/out/render/CardRendererTest` (`./gradlew test -Prender`로 실제 크로미움, `build/render-out`에 JPEG)
- `ad/adapter/out/render/CardDesignRenderTest` (-Prender): 규칙을 지킨 AI 디자인은 그려지고, 어긴 디자인은 카드별 이유로 돌아옴
- `ad/adapter/out/render/PhotoStyleTest`: 같은 시드의 모양 유지, 모든 후보 선택, 룩북형 상자·말풍선 제외, '사진 위' 카드 적용과 제외 범위, 자동이면 표지만 띠·나머지는 나눔, 룩북형 사진 카드는 띠·나눔·상자 없이 `caption` (기본 테스트)
- `ad/domain/render/PhotoPlacementTest`·`PhotoShapeTest`: `PlacementPolicy`·`PhotoFit`의 역할·사진 모양·광고 옵션별 사진 자리, 제품 위치에 따른 띠·나누기와 자르는 위치 (기본 테스트)
- `ad/adapter/out/render/CardRendererTest.photoCropAndBandFollowProductFocus` (-Prender): 가로·3:4·2:3 가짜 사진에 파란 제품을 왼쪽·오른쪽·위·아래에 두고 소개형·혼합형을 그린다 (`build/render-out/focus-*`). 제품이 아래인 표지는 위치를 알 때 파란 제품이 2배 넘게 보이는지 센다
- `ad/adapter/out/render/LookbookRenderTest` (-Prender): 룩북형을 실제 패션 사진(`web/public/examples/photos/fashion-*.jpg`)으로 위치 있음·없음, 합성 사진으로 제품이 아래인 경우를 그려 `build/render-out/lookbook-sheet.jpg`에 모은다 (색 상자가 없고 제품이 잘리지 않는지 눈으로 본다)
- `ad/adapter/out/render/PhotoCropRenderTest` (-Prender): 세로로 긴·가로로 넓은·작은·가장자리 제품을 실제 사진(머그·병)과 합성 사진(모서리 노란 표시)으로, 위치 있음·없음을 소개형·혼합형으로 그려 `build/render-out/crop-*-sheet.jpg` 한 장씩 남긴다 (눈으로 본다)
- `ad/adapter/out/render/CardRendererTest.photoAndTextSplitWithRealPhotos` (-Prender): 웹 예시의 실제 사진(가로·3:4·2:3)으로 소개형·혼합형 최대 길이와 짧은 글, `build/render-out/split-*`
- `ad/adapter/out/render/CardRendererTest.everyPhotoStyleRendersWithMaxLengthText` (-Prender): '사진 위' 옵션으로 5가지 모양 × 모든 틀 × 띄어쓰기 있는 글·없는 글. 최대 길이를 채우고 사진을 빼는 우회 없이 넘침 검사, `build/render-out/style-*`에 JPEG
- `ad/adapter/out/render/CardFilesTest`: 사진 없는 제품의 배경 비우기·같은 제품 배경 선택·한 제품의 기존 배경 유지 (크로미움 불필요)
- `ad/adapter/out/render/DesignHtmlTest`: 스크립트·이벤트·@import 제거
- `ad/adapter/out/render/CardPageTest`: 배치 규격 CSS 변수 값, card.css가 카드 크기·띠 높이를 숫자로 쓰지 않고 알려진 변수만 읽는지, 옆 상자·여백 몫 (크로미움 불필요)
- `ad/adapter/out/render/LayoutSpecRenderTest` (-Prender): 그린 카드 크기·띠 높이·나눈 글 칸 몫·옆 글 상자 자리를 재서 `LayoutSpec`과 대조

CardDesign·RenderInput·Palette·Rgb·LayoutChoice·LayoutSeed·LayoutSpec·PlacementPolicy·PhotoFit은 [ad/domain/render](../../../domain/render)에 있다. 그리기 실패는 `ad/application/port/RenderException.java`로 전한다. CardRenderer는 CardPainter 포트를 구현한다.

예시 선택이 있으면 `DesignPainter`·`DesignHtml`이 사진 최소 영역, contain, 글과 사진 분리와 위/아래 순서를 검사한다. 실패한 AI 디자인은 기존 재시도 후 기본 틀로 돌아간다. `CardHtml`과 `card.css`도 선택한 사진 영역·위/아래 배치를 지킨다. `TemplatePainter`는 이 경우 글 넘침 때문에 사진을 없애지 않고 실패로 알린다.

분리 여부만 필요한 `CardHtml`·`DesignPainter`는 입력의 `textLayout=SEPARATE`를 사용한다 (`Look.textLayoutOrDefault()`가 예시 선택에 적용). 위/아래 순서·사진 최소 영역은 예시 선택 값을 그대로 읽는다. `TemplatePainter`는 예시 선택과 틀의 사진 유지 정책에 따라 사진 제거를 제한한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

## 방향별 흐름과 지시문 v2

`TemplatePainter.java`·`DesignPainter.java`·`LengthCheck.java`는 렌더링 옵션의 방향으로 같은 칸 제한을 복원한다. 비교 기준·같은 기준 대조·후기 인용·혜택 조건은 일반 카드로 그린다. `CardFills.java`의 num 순번은 기존 장점·지식에만 둔다. 순번과 근거 표시는 다르며 근거 필요 여부는 CardSpec의 claim 칸이 정한다. `CreativeRenderTest.java`는 이 네 역할의 렌더링을 검사한다(-Prender).

`CardHtml.java`는 틀의 `minimalPhotos` 정책으로 사진만 HTML(`MinimalCardHtml`)을 고른다. 원본을 contain으로 보여 주고 남는 자리는 브랜드 색으로 채운다. 표지에만 작은 제품명·브랜드명과 아래 그늘을 넣고 번호·로고·기기 틀·구매 안내는 넣지 않는다. 앱 캡처·누끼도 같은 방식이다. `TemplatePainter`는 이 구성의 넘침을 사진 제거로 처리하지 않는다. `MinimalCardHtmlTest.java`는 HTML과 이스케이프, `CardRendererTest.photoOnlyRendersLongNamesPortraitLandscapeAppAndCutout`는 긴 이름·세로/가로·앱·누끼 JPEG를 검사한다.

`MixedCardHtml`·`TemplatePainter`·card.css는 혼합형의 표지·특징·장면·후기·혜택·구매 안내 6종을 역할별 배치로 그린다. 장점은 글 칸 높이를 글 양에 맞추고, 표지·장면의 띠는 글 높이까지 줄이되 정해진 최대 높이를 지킨다. 자료 원문과 출처를 이스케이프하고 역할별 길이·글 넘침을 검사한다. 테스트: `MixedCardHtmlTest.java`, `CardRendererTest`의 긴 문안 6종(render 태그).

카드에 "3 / 8" 같은 장 번호를 그리지 않는다. 기본 틀(`CardHtml`)과 AI 디자인의 채울 자리(`CardFills`·지시문)에는 장 번호가 없으며, 저장된 디자인의 `page` 자리는 `design-fill.js`가 지운다. 장점·지식 카드 안의 순번(`num`, "POINT 01")은 표시한다.

상세 카드: `MixedCardHtml`은 SPEC 카드에 제목과 `RenderInput.Options.specs`의 항목·내용 표(`mixed-specs`·`mixed-spec-row`)만 그린다. 다른 칸이 남아 있어도 그리지 않고 글자는 이스케이프한다. `denseSpecs`는 접힌 줄 합이 8줄을 넘으면 작은 글자(`dense`)로 바꾼다. 사진은 위쪽에 꽉 채우고 어둡게 하지 않으며, 사진이 없으면 가운데. 테스트: `MixedCardHtmlTest.specCardDrawsEnteredTableOnly`, `CardRendererTest.mixedSpecCardFitsSixLongestLinesWithAndWithoutPhoto`(-Prender, 6줄·항목 20자·내용 40자·작은 글자 직전 경계·실제 같은 표 × 사진 있음/없음, `build/render-out/mixed-spec-*.jpg`).

`TemplatePainter.java`는 CardStyle의 색 정책과 PlacementPolicy의 분위기 선호·연속 배치 제한을 적용하고 실제 최종 배치를 기록한다. `CardHtml.java`는 일반·혼합형(`MixedCardHtml`)·사진만(`MinimalCardHtml`) HTML 모두에 선택한 style-* 클래스와 제목/본문 글꼴 변수를 붙인다. 분위기가 없으면 기존 HTML을 유지한다. `PhotoStyleTest.java`가 크로미움 없이 클래스·글꼴 변수를 검사한다.

`CardHtml`·`TemplatePainter`는 `usesRoleSlots` 정책으로 역할별 HTML·고정 배치를 고른다. 넘침 때 사진 제거는 `canRemovePhotoForText` 정책과 예시 선택 여부로 정한다.

브랜드 이름은 `CardRole.showsBrand()`에 따라 표지·구매 안내에만 넣는다. 기본 틀의 사진 위 구매 안내에도 아래 작은 브랜드를 두며 흰 글·그림자로 읽히게 한다. 혼합형 위 띠는 브랜드를 글 묶음 안에 두고 제목과 제목 글자 크기의 0.4배를 띄운다. 혼합형 띠 안에서는 띠 글자색을 쓰고, 사진 위 브랜드는 그림자 없는 글자로 둔다. 장점의 ‘등록한 특징·근거’ 표시는 넣지 않는다.

고정 구매 안내 줄은 `CardCopy.needsProfileLink()`가 필요하다고 할 때만 넣는다. 제품명·가격 상자는 유지한다. `CardFills`도 실제 문안이 있으면 같은 규칙으로 link 값을 비운다. AI 디자인에서 link 자리는 허용하되 필수 검사 대상은 제품명·가격이며, 비운 안내와 충돌하지 않는다. 사진 없는 구매 안내의 글 묶음은 가로·세로 가운데다.

`CardPolishHtmlTest`는 두 틀의 역할별 브랜드·근거 표시 제거·안내 줄·AI 채울 값을 확인한다. `CardPolishRenderTest`는 공개 `CardRenderer.render(RenderInput)`만 사용해 혼합형 6장과 룩북형, CTA 안내 있음/없음을 실제 사진으로 그려 `build/render-out/polish-sheet.jpg`와 개별 JPEG를 남긴다. 같은 시험 파일을 수정 전 코드에서도 실행할 수 있다. `LayoutSpecRenderTest`는 혼합형 짧은 글·긴 글의 칸 높이와 가로 사진 한도도 잰다.

`PageScripts.COVER_BRAND`는 사진 자르기 뒤 혼합형 표지 브랜드 자리의 픽셀 대비와 `PhotoFocus` 제품 박스 겹침을 확인한다. 흰색·밝은 카드의 글자색 중 대비가 충분한 쪽을 고르고, 제품과 겹치거나 두 색 모두 대비가 모자라면 브랜드를 제목 위 `in-band`로 옮긴 뒤 글 맞춤을 다시 한다. 분리 표지는 글 묶음을 세로 가운데에 둔다. 혼합형 위·아래 띠는 `LayoutSpec`의 대칭 여백과 전환 길이를 CSS 변수로 읽는다.

`CardHtml`은 `PlacementPolicy.overlayLocked` 결과로 `overlay-locked`와 그늘을 붙인다. 보호된 사진 위 글은 분위기 상자·사진 자르기 장식 없이 흰 글을 쓴다. `CardPage`는 `LayoutSpec.BODY_MIN`을 `--body-min`으로 옮기며 `PageScripts.FIT`는 1차로 이 최소 크기를 지키고, 계속 넘치면 본문·부제를 max(18px, 원래 크기×55%)까지 줄인다. `PageScripts.SOLID_CONTRAST`는 단색 글 칸의 대비가 4.5:1보다 낮으면 흰색·검정 중 대비가 높은 색으로 고치고 어두운 글의 그림자를 지운다. 사진 그늘·브랜드·단색 글 칸은 같은 WCAG 휘도 계산을 쓴다. 본문·부제·작은 글씨는 Pretendard·굵기 500 이상이다.
