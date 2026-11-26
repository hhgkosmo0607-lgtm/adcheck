# render — 그리기 값과 계산

| 파일 | 역할 |
| --- | --- |
| `RenderInput.java` | 카피·AdBrand·AdProduct·사진(바이트·제품 위치)·광고 옵션. Options.cardStyle로 분위기·글꼴 변수를 전달 |
| `CardDesign.java` | AI 디자인 값과 카드별 수정본 합치기 |
| `LayoutChoice.java` | 같은 시드에 같은 카드 배치·사진 글 모양 선택 (모양: shadow·box·outline·bubble·quiet). 틀 차이는 `TemplateType` 정책으로 묻는다: 화면 캡처 틀(`screenPhotos`)은 shadow 하나, 룩북형(`captionsPhotos`)은 상자·말풍선 없음. 표지·구매 안내(`CardRole.fixedLayout`)는 고정 |
| `PhotoPlacement.java` | 기본 틀 카드의 사진·글 배치 종류 (나누기 위아래·좌우, 표지·장면 꽉 채우기+아래 띠·위 띠, 옆 글 상자, 룩북 글, 사진 위, 그늘, 캡처, 누끼). 배치마다 제품을 둘 자리와 사진 위 글 자리(카드 비율)를 가지고, 꽉 채우는지·나누는지·넘칠 때 다시 그릴 배치(`roomier`)를 답한다 |
| `PlacementPolicy.java` | 틀·역할·사진·광고 옵션으로 배치를 고른다 (한 곳). 광고 안 역할 차례(`roleOrdinal`)를 받는 `choose`가 혼합형 세 번째 특징을 룩북 모양(장면처럼 사진 꽉·띠 위 글)으로 고른다. 띠가 제품을 가리면 위 띠·나누기, 옆 글 상자, 룩북 글 자리, 같은 배치가 세 장 이어지면 다른 배치로 |
| `PhotoFit.java` | 배치 하나에 사진을 넣는 계산: 글 자리가 제품을 가리는 몫(`hides`), 제품이 크게 잘리지 않는 사진 칸 몫(`needs`)과 그 범위(`room`→`PhotoRoom`: 최소는 제품이 들어가는 몫, 최대는 사진이 확대 없이 들어가는 몫. 혼합형 장점은 최대 제한 없이 글에 맞춰 늘리고 남는 곳은 렌더러가 흐린 같은 사진으로 채운다), 실제 칸에 넣기(`fit`: 꽉 채워 자르기, 나눈 칸에서 크게 잘릴 때만 전체 보이기) |
| `PhotoRoom.java` | 나눈 칸의 사진 몫 범위 값 |
| `LayoutSpec.java` | 배치 규격 한 곳: 카드 크기(1080×1350), 가장자리 여백, 띠 높이(38%)·감성 띠, 나눈 글 칸 몫(위아래 22~45%, 좌우 30~50%, 혼합형 장점 30~46%, 누끼·감성), 옆 글 상자 너비, 사진 칸 어림값, 룩북 그늘 기본 40%·최대 65%·흰 글 대비 4.5:1. 배치 계산과 card.css(렌더러가 넣는 CSS 변수)가 같이 쓴다 |
| `PhotoShape.java` | 사진 크기·제품 위치. 세로로 긴 사진 기준, 꽉 채울 때 제품이 잘리는 몫(`cut`), 여백은 들어가는 만큼 두며 제품 쪽으로 자르는 위치(`crop`), 사진 전체 보이기(`whole`), 띠에 가리는 몫 계산, 확대 없이 한 변에 맞춘 다른 변 길이(`heightAt`·`widthAt`) |
| `LayoutSeed.java` | 요청 ID에서 레이아웃 시드 계산 |
| `Palette.java` | 배경·글자 색 쌍과 브랜드 색 보정·밝은 톤 계산 |
| `Rgb.java` | RGB 색과 hex 변환·어둡게 하기·흰색에 섞기·휘도·대비 계산 |

`Palette`·`Rgb`·`LayoutChoice`는 불변 record다. 색 계산은 `Rgb`, 대비 보정은 `Palette`, 시드별 선택은 `LayoutChoice`가 맡는다. 요청 ID를 숫자 시드로 바꾸는 `LayoutSeed`는 그대로 쓴다.

HTML·Playwright 구현은 `ad/adapter/out/render`에 있다. `ad/adapter/out/render/PhotoStyleTest`와 렌더링 테스트로 확인한다.

## 테스트

- `ad/domain/render/PhotoPlacementTest`: `PlacementPolicy`·`PhotoFit`을 함께 본다. 역할·사진 모양·광고 옵션·혼합형별 사진 자리, 제품 위치에 따른 띠 위치·나누기·옆 글 상자, 세로로 긴 제품은 좌우·가로로 넓은 제품은 위아래, 사진 칸 몫 늘리기·가로 사진은 확대 없는 몫까지만(`room`), 꽉 채우는 카드는 늘 cover·나눈 칸은 크게 잘릴 때만 전체 보이기
- `ad/domain/render/PhotoShapeTest`: 세로로 긴 사진, 제품 쪽으로 자르기(사진 끝에서 멈춤), 잘리는 몫, 둘레 여백 지키기, 칸보다 큰 제품은 칸을 다 덮게, 전체 보이기, 띠에 가리는 몫
- `ad/domain/render/RenderValuesTest`: 옮기기 전 색 15개(기본·밝은 톤), 시드 7개 × 틀 4개의 글 모양, 시드 7개 × 사진 조합 5개와 빈 카드 목록의 배치를 고정값과 비교한다. 표지·구매 안내 뒤 선택 초기화도 포함한다. 크로미움 없이 기본 테스트로 돈다.

`RenderInput.Options.creativeChoice`: 광고별 사진/설명 우선과 사진 영역 조건. 예전 3항목 생성자와 null 기본값을 유지한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

`RenderInput.Options.extras`는 혼합형의 후기 출처와 구조화된 혜택 가격·기간·조건을 기본 틀에 전달한다. 예전 생성자도 유지한다.

`RenderInput.Options.specs`: 혼합형 상세 카드에 그대로 그릴 상세 정보(브리프 `MixedLayout.specs` 사본). 없으면 빈 목록. 예전 5항목 생성자를 유지한다.

`PlacementPolicy`는 구성·역할별 디자인 안을 고른다. 역할 차이는 `CardRole`의 정책(`bleedsPhoto` 표지·장면, `besideProduct` 제품 등장·장점, `purchaseInfo`)으로 묻는다. 제품 등장·장점은 제품 반대쪽 빈 곳에 옆 글, 설명 카드는 분리한다. 룩북형 사진 카드(`captionsPhotos`, 자동 배치)는 표지까지 `CAPTION`(사진 위 아래쪽 글)·`CAPTION_TOP`(제품이 아래면 위쪽 글)으로 띠·상자·나누기를 쓰지 않고, 분위기·연속 배치 바꾸기·`roomier()`도 적용하지 않는다. 제품이 꽉 채운 카드에 안 들어가도 나누지 않고 흐린 띠 없이 꽉 채운다. 구매 안내는 그늘 그대로. 제품 위치가 없으면 기존 역할별 배치를 유지한다. 띠·옆 글이 넘치면 `roomier()`의 위아래 분리로 다시 그린다.

`PlacementPolicy.choose(..., previous)`는 분위기의 분리·사진 선호를 적용하고, 실제로 그린 세 장과 같은 배치라면 다음 장을 다른 허용 배치로 고른다. 사용자 지정 글 배치·예시 선택·사진만·화면 캡처·누끼는 고정한다. 혼합형 설명 칸은 위아래 배치만 허용한다. 대체 배치가 없으면 원래 배치를 쓴다. 분위기 없는 Options의 클래스·글꼴 변수는 빈 값이다.

`PlacementPolicy`는 `usesRoleSlots` 정책으로 역할별 고정 칸을 지키며 분위기와 연속 배치 변경을 제한한다.

혼합형 장점의 `PhotoFit.room(template, options, role)`은 사진 모양·제품 위치로 사진 몫을 제한한다. 다른 혼합형 역할은 고정 칸을 유지한다. `PhotoPlacementTest.mixedOnlyAdaptsBenefitPhotoRoom`이 역할별 범위를 확인한다.

`LayoutSpec`은 혼합형 띠의 대칭 여백·사진 전환 길이(`BAND_PAD`·`BAND_FADE`)와 분리 표지 여백(`PANEL_PAD`)도 정한다. 띠 높이 상한과 역할별 사진·글 칸 몫은 유지한다.

`PlacementPolicy.overlayLocked`가 사진 위 글의 분위기 상자 허용 여부를 한 곳에서 정한다. 룩북 그늘 배치와 사용자 OVERLAY는 분위기가 바꾸지 않는다. 분위기 배치 성향은 AUTO에서만 적용한다. 나눈 칸·화면 캡처·누끼·혼합형 역할 배치는 유지한다. `LayoutSpec.BODY_MIN`은 본문·부제의 1차 최소 크기 34px이며 CSS와 글 자동 맞춤이 함께 쓴다. 계속 넘치면 2차로 max(18px, 원래 크기×55%)까지 줄인다.
