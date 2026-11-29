# 렌더링 어댑터 검사

기존 CardRendererTest·CardDesignRenderTest·DesignHtmlTest·PhotoStyleTest·CardFilesTest로 기본 그리기·AI 디자인·정화·사진을 검사한다.

`PhotoStyleTest.focusedLayoutsKeepTheirPhotoAndFitPanel`은 위 띠·좌우 옆 글의 클래스와 사진·글 전체 넘침 검사 연결을 확인한다. `MixedCardHtmlTest.focusedCoverCanMoveBandOrSeparateWithoutLosingCopy`는 혼합형 표지가 위 띠나 분리 배치로 바뀌어도 문안을 유지하는지 확인한다.

`CardRendererTest.photoCropAndBandFollowProductFocus`는 가로·3:4·2:3 합성 사진의 왼쪽·오른쪽·위·아래 제품 위치를 그린다(`-Prender`, `build/render-out/focus-*`). 기본 테스트에는 포함되지 않는다.

`LookbookRenderTest.java`: -Prender 선택 실행. 룩북형을 실제 패션 사진(위치 있음·없음)과 제품이 아래인 합성 사진으로 그려 `build/render-out/lookbook-*`(모음 `lookbook-sheet.jpg`)을 남긴다. 사진 카드에 색 띠·글 상자·나눈 글 칸·흐린 띠가 없고 사진이 꽉 차는지 눈으로 본다.

`PhotoCropRenderTest.java`: -Prender 선택 실행. 세로로 긴·가로로 넓은·작은·가장자리 제품 × 위치 있음·없음을 실제 사진과 합성 사진으로 그려 `build/render-out/crop-*`(카드별과 경우별 모음 `-sheet.jpg`)을 남긴다. 흐린 띠 없이 꽉 차고 제품이 크게 잘리지 않는지 눈으로 본다. 혼합형 장점에 가로로 넓은 사진·짧은 글을 넣으면 글 칸이 줄고 사진 칸이 카드 높이 65% 넘게 내려오는지 재고 `wide-fill-*.jpg`를 남긴다.

`FitPanelRenderTest.java`: -Prender 선택 실행. 글 배치를 '사진과 글 나누기'로 두고 짧은 글·긴 글 × 가로·정사각·세로로 긴 사진(큰 제품·작은 제품)·제품 위치 없는 가로 사진을 그려 `build/render-out/fit-panel-*`(모음 `fit-panel-sheet.jpg`)을 남긴다. 글 칸이 글 양에 맞춰 줄고 남는 자리가 사진 칸으로 가는지, 가로 머그 사진의 양쪽 손잡이가 칸 끝에서 잘리지 않는지, 짧은 글의 좌우 글 칸이 좁아지는지 눈으로 본다.

`CreativeRenderTest.java`: -Prender 선택 실행. 실제 AI 없이 합성 사진으로 사진 우선/설명 우선의 JPEG 크기와 사진 위치를 검사하고 build/render-out/creative-*.jpg를 남긴다.

CreativeRenderTest는 AI 디자인 검사도 실행해 cover 자르기를 거절하고 contain 및 분리 배치를 통과시키는지 확인한다.

`CreativeRenderTest.java`: 역할 CRITERION·COMPARE·QUOTE·TERMS를 일반 카드로 렌더링(-Prender).

`CreativeRenderTest.java`: choice-v2 선택·자료와 CardFlow 명세로 QUOTE 120자, CRITERION 기준 30자·단위 20자·기준일, TERMS 쉼표가 있는 최대 두 가격·기간, COMPARE 최대 칸 길이를 그린다. 사진 먼저·글 먼저 모두 사진 가능한 카드에 시험 사진을 넣고 모든 결과가 1080×1350인지 확인한다. 대상 이미지는 build/render-out/longest-*.jpg에 남긴다.

`MinimalCardHtmlTest.java`: 사진만 카드의 글·번호·로고·기기 틀 없음, 표지 이름 이스케이프. `CardRendererTest`는 사진만 구성의 긴 이름·세로/가로 사진·앱·누끼 그리기를 검사한다(-Prender).

`MixedCardHtmlTest.java`: 혼합형 6역할의 최대 길이 문안과 HTML 구조·길이 검사. `CardRendererTest`는 render 태그로 실제 넘침·JPEG를 확인한다.

`MixedCardHtmlTest.specCardDrawsEnteredTableOnly`·`CardRendererTest.mixedSpecCardFitsSixLongestLinesWithAndWithoutPhoto`: 상세 카드의 입력 그대로 표·이스케이프·남은 칸 안 그림, 6줄 가장 긴 글과 작은 글자 직전 경계·실제 같은 표를 사진 있음/없음으로 그려 넘침 없이 1080×1350인지(-Prender).

`PhotoStyleTest.java`는 모든 분위기의 CSS 클래스·글꼴 변수와 분위기 없는 옵션의 기존 HTML을 검사한다.

`CardPageTest.java`: 배치 규격(`LayoutSpec`)을 옮긴 CSS 변수 값, card.css가 카드 크기·띠 높이를 숫자로 쓰지 않고 렌더러가 넣는 변수만 읽는지(배치 규격 변수는 모두 쓰는지), 옆 글 상자·여백 몫이 맞는지 크로미움 없이 검사한다.

`LayoutSpecRenderTest.java`: -Prender 선택 실행. 그린 카드의 크기·아래/위 띠 높이·위아래와 좌우로 나눈 글 칸 몫·옆 글 상자 너비와 여백을 재서 `LayoutSpec`과 같은지 확인한다. 배치를 고를 때 쓴 값과 그린 값이 따로 바뀌면 실패한다.

`CardPolishHtmlTest.java`: 기본 틀·혼합형의 모든 역할 × 사진 유무에서 브랜드는 표지·구매 안내에만, 근거 표시 없음, 고정 구매 안내 줄·AI 채울 값, 위 띠 안 브랜드 위치를 검사한다.

`CardPolishRenderTest.java`: -Prender 선택 실행. 기존 공개 렌더링 입구만 써서 수정 전·후에 같은 시험 파일로 비교한다. 혼합형 6장(표지·짧은 장점 2장·긴 장점·장면·구매 안내)과 룩북형 6장을 실제 생활용품·패션 사진으로 그린다. CTA 본문의 프로필 링크 안내 있음/없음을 모두 그려 `build/render-out/polish-sheet.jpg`(위부터 혼합형 안내 있음·룩북형 안내 있음·혼합형 안내 없음·룩북형 안내 없음)과 개별 `polish-*.jpg`를 남긴다. 렌더러가 글 넘침을 검사하고 JPEG 크기도 확인한다.

`LayoutSpecRenderTest.mixedBenefitHugsCopyAndRespectsWidePhotoLimit`: 혼합형 짧은 글·긴 글의 글 칸 높이와 넓은 사진의 확대 없는 높이 한도를 잰다. `CardPageTest`는 혼합형 장점의 CSS 변수(30~46%)도 검사한다.

`LayoutSpecRenderTest.lookbookShadeTracksTextAreaBrightness`는 밝은·어두운 합성 사진과 실제 패션 예시 사진에 짧은 흰 부제를 위·아래로 그린다. 그늘 농도 범위와 밝은 사진의 대비를 검사하고 `build/render-out/copyq-*.jpg`를 남긴다. `CardPolishHtmlTest`는 기본 틀·혼합형·AI 채울 값의 숫자 가격 표시를 확인한다.

`MixedCardHtmlTest.coverBrandIsFlatAndHasAnExplicitPhotoPosition`은 사진 위 브랜드 클래스와 그림자 제거를 확인한다. `LayoutSpecRenderTest.mixedCoverBrandAndBandSpacing`은 밝은·어두운 사진의 브랜드 색, 제품 겹침·대비 부족 때 `in-band` 이동, 분리 표지의 가운데 정렬, 장면 한 줄·두 줄·위 띠의 대칭 여백과 높이 상한·넘침을 검사한다. `-Prender` 실행 때 `build/render-out/cover-brand-*.jpg`를 남긴다.

`ExamplesRefreshTest.java`: 기본 테스트는 웹의 장르별 구성 문구 16묶음과 생성용 4묶음을 현재 `CopyQuality`·`StyleRules`로 검사한다. 그림 생성은 `-Pexamples --tests '*ExamplesRefreshTest' --rerun-tasks`로 따로 고른다. 무료 로컬 사진·고정 문구·고정 배치 시드로 장르 예시 12장과 홈 쇼케이스 15장을 그린 뒤 공개 파일을 덮어쓴다. 모든 그림은 1080×1350이며 실제 AI·DB·외부 서비스는 쓰지 않는다.

`MoodOverlayRenderTest.java`는 다섯 분위기 × 나눈 칸·OVERLAY·룩북 아래 글·룩북 위 글 × 밝은·어두운 사진을 그린다. 글을 숨긴 PNG 배경 픽셀과 실제 글자색을 `Rgb.contrast`로 비교해 제목 3:1·본문/부제 4.5:1 이상을 검사한다. 본문 글꼴·굵기·최소 크기, 상자 배경·사진 자르기 없음, 그늘 있음, 어두운 글의 그림자 없음, 글 넘침도 검사한다. `./gradlew test --offline -Prender --tests '*MoodOverlayRenderTest'`로 실행하며 `build/render-out/mood-overlay-*.jpg`를 남긴다. `PhotoStyleTest`는 모든 분위기의 보호 클래스·그늘·상자 HTML 제거를 검사한다.
