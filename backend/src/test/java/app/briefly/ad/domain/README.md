# domain — 테스트

`CardFlowTest.java`: 6방향 역할·사진·장수 경계·제품 순서·필수 글과 부분 수정 위치·사진 배정·기존 JSON 호환.

`CardFlowTest.java`: QUOTE·CRITERION의 사진 없음과 AUTO·ALL 사진 배정, 120자 원문을 담는 칸 길이를 확인한다.

`CardFlowTest.java`의 혜택 카드 필수 표시는 쉼표가 있는 choice-v2 가격을 쓴다.

`TemplateCardCountTest.java`는 사진만 구성의 표지·빈 PHOTO 반복·추천 제외·사진 수 경계를 확인한다. `CardCountTest.java`의 사실 기반 자동 장수·`CardFlowTest.java`의 예시 흐름 검사는 카드 글을 쓰는 틀에만 적용한다.

`MixedFlowTest.java`는 특징 카드 사실 배정(핵심 사실 먼저·장수 줄이면 앞에서부터·JSON 왕복·예전 구성은 배정 없음)과 근거 번호 좁히기·정해 둔 사실을 안 쓴 카드만 문제로 내기도 확인한다.

`MixedFlowTest.java`: 24개 조합의 브리프·장수·역할, 거절 3종, 기존 자료 검사, JSON 저장과 편집 규격·사진 중복 방지를 확인한다.

`MixedFlowTest.java`는 `MixedLayout`의 빠진 카드 목록·빌더·Brief 전환·JSON 왕복, 필드 없는 예전 JSON과 notes에 영향받지 않는 카드 규격도 검사한다.

`MixedFlowTest.java`: 상세 정보 있음/없음 × 장면 있음/없음의 카드 순서·장수·빠진 이유·브리프 사본(JSON 왕복), 상세 카드 규격(디테일 사진·제목만), 상세 정보 필드 없는 예전 구성 JSON. 24조합 시험은 상세 정보가 없는 예시 제품이라 빠진 카드가 하나 더 있다.

`MixedFlowTest.selectedCountsKeepOriginalOrderAndOmittedReasonsAndSpecsSnapshot`는 8장 자료의 3~8장별 카드 목록·빠진 이유·상세 사본·전체 장수 호환을 확인한다. `mixedRangeAndReplyUseSelectedCount`는 범위 밖 거절과 제품·통합 요청·되묻기 답변의 선택 장수 보존을 확인한다.

`CardPolishTest.java`: 역할별 브랜드 표시·혼합형 사진 칸 조절 정책, 제목·부제·본문의 구매 안내 줄 판단(프로필 링크·프로필링크·줄바꿈·없음·빈 문안).

`MixedClientParityTest.java`는 `briefly.repoRoot` 아래 웹 파일의 사진 카드 기준 상수가 `MixedFlow.PHOTO_CARD_MIN_PHOTOS`와 같은지 검사한다. 이 저장소에는 앱(mobile) 폴더가 없어 앱 대조 사례는 뺐다.

`ContentRulesTest.java`: 캐러셀 0·1·2·10·11장 경계, 사용량 없음·빈 목록·일부 비용 없음의 합계, 일반 지식 순서와 편집 감지.
