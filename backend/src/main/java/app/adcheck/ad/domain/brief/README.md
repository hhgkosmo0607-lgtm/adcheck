# brief — 브리프 규칙

`BriefResolver.java`: 빈 값의 기본값·근거·되묻기 질문과 추천 답을 만든다. 질문이 모두 끝나면 `CardStyle.choose`로 직접 선택 → 요청 글 → 말투 → 목적 → 장르 → 깔끔 순으로 분위기를 확정한다. 주제 자료와 제품별 사실 번호를 구분한다.

`BriefExtraction.java`: AI가 뽑은 값. AI 호출·JSON 해석은 기존 `ad/adapter/out/ai/BriefNormalizer`에 남는다.

사실은 추측하지 않고 선택은 추천한 뒤 확인받는다. `ad/domain/brief/BriefResolverTest`로 확인한다.

`BriefAssembly.java`: 새 요청의 제품·여러 제품·주제 브리프 조립 규칙. 장르·틀·장수·특징·제품별 근거·예시 사진 조건을 검사한다. 장르가 없거나 저장된 값이 잘못되었으면 `Genre.DEFAULT`를 쓴다. 제품 경로는 `productDraft` 한 번으로 꾸밈·틀·장수·특징·사진을 검사한 사본을 돌려준다. 내부 단계는 private이며 저장을 하지 않는다. 카탈로그 쓰기는 모든 검사·추출·resolve가 끝난 뒤다. 단일 제품 통합 입력은 브랜드 대조 뒤 근거 있는 첫 특징을 고른다. 주제 경로의 `subjectDraft`는 자료와 추가 요청을 보존한다.

테스트: `BriefAssemblyTest`가 장르 기본값·틀 선택·장수 경계·로고 제외·꾸밈 보완·제품별 근거·오류 문구를 확인한다. 기존 제품 경로의 미선택 틀·목표와 주제 경로의 말투 공백 처리 차이도 유지한다.

`BriefAssembly.java`는 방향별 필수 카드가 장수에 들어가는지도 확인하고 저장 전에 쉬운 범위 오류로 거절한다. 순서 계산은 CardFlow에 맡긴다.

`BriefAssembly.java`는 사진만 구성과 예시 선택·주제 정보글·여러 제품의 조합을 거절한다. 입력 장수는 무시하고 로고를 뺀 사진 수로 맞추며, 사진 전부 사용·글 배치 자동으로 고정한다. `BriefAssemblyTest`가 사진 수 경계와 세 조합 거절·앱 장르·누끼 옵션 보존을 확인한다.

`BriefResolver.java`는 AI 추출로 직접 선택 전용 틀을 고르지 않는다. `BriefAssembly.resolvePhotos`로 되묻기 답변 뒤에도 사진 수·조합·옵션을 같은 규칙으로 확인한다.

`BriefAssembly.resolvePhotos`는 `fixedCardFlow` 정책을 보고 혼합형 구성 조립을 `resolveMixed`(이 클래스의 private 메서드)로 한다. 입력 조합과 추가 자료는 위임 전에 검사한다. 이 메서드는 사실·사진·제품 상세 정보로 자동 장수와 3장~자동 장수 범위를 정하고, 특징 수·장면 유무·빠진 이유·근거 있는 사실 번호·상세 정보 사본을 `MixedLayout`에 남긴다. 되묻기에서도 같은 검사·계산을 쓰며 notes에 구성 안내를 더하지 않는다. 날짜가 필요한 productDraft·subjectDraft·resolvePhotos·BriefResolver.resolve는 호출자가 준 LocalDate로 자료 유효성을 확인한다. 도메인은 현재 날짜를 읽지 않는다.

`BriefAssembly.resolvePhotos`는 일반 단일 제품의 장수도 `CardCount.forProduct`로 맞춘다. 사진이 많아도 장수를 늘리지 않는다. 선택한 장수가 내용 상한보다 크면 줄이고 참고 사항에 장수 조절 설명을 보존한다. 엔진은 이 설명을 결과 안내로 돌려준다.

`BriefAssembly`는 내용에 맞춰 장수를 줄이면 요청 장수·근거 수·결정 장수를 `CardAdjustment`에 담는다. AI 참고 문장은 그 값에서 만들고, 결과 안내는 notes 문장을 다시 읽지 않는다. `BriefAssemblyTest`는 새 JSON 왕복·초안 사본·Brief 완성 뒤 값 보존과 값이 없는 예전 JSON의 안내 생략을 확인한다.

`BriefAssembly`는 제품 하나·여러 제품·주제의 대상 입력을 `Brief.requestTarget`으로 조립한다. 빈 입력은 누구나 대상으로 고정하고 제품에 기억된 대상은 덮어쓰지 않는다. 대상 항목을 보내지 않은 기존 요청(null)은 `BriefResolver`에서 제품·브랜드 기본값을 쓴다. 테스트: `BriefAssemblyTest`의 빈 대상·직접 입력·기존 요청 기본값 검사.
