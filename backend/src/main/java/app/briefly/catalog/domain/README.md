# catalog/domain — 값과 사진 규칙

스프링·DB·JSON 없이 브랜드와 제품의 값을 나타낸다.

| 파일 | 역할 |
| --- | --- |
| Brand.java | 브랜드·말투(Tone)·디자인(Design)·품목 분류 |
| BrandFact.java | 장점 내용과 근거 |
| Asset.java | 로고·제품 사진·사용 장면·디테일의 저장 정보와 선택 위치(`PhotoFocus`, 없으면 null). 분석 상태(PENDING·AI·USER)와 사용자 종류 변경·AI 덮어쓰기 금지 규칙. 기존 생성자는 AI 상태 |
| Product.java | 제품 이름·가격·판매 링크·타깃·장르·상세 정보(`shared.domain.ProductSpecs`, 없으면 빈 목록) |
| ProductPhotos.java | 제품당 15장 한도, 대표 사진 = 순서상 맨 앞(`cover`), AI가 못 붙였을 때의 기본 종류(`defaultKind`: 첫 사진은 PRODUCT, 그다음 사용 장면·디테일 중 적은 쪽), 순서 바꾸기 검사(`requireSameSet`: 사진 전부 한 번씩, 남의 사진은 404) |
| PhotoRules.java | JPEG·PNG·WebP 형식·짧은 변 400px·제품 사진의 로고 금지·가져오기 전 소유 확인. 용량은 스프링 multipart 설정에서 제한 |
| ReviewCandidates.java | 원문에 그대로 포함된 120자 이하 후기만 중복 없이 원래 순서로 최대 8개 선택 |

기존 값 이름은 API 스키마 이름이므로 유지한다. 광고 옵션은 shared.domain의 값을 함께 쓴다. 다른 업무 모듈의 domain은 쓰지 않는다. 쓰지 않는 Brand.withColor·Design.withColor·Design.options·BrandFact.hasEvidence는 제거했다. 제작용 사본의 동작은 ad.domain.context에 있다. 사진 규칙과 사용자 분리는 기존 API 흐름 테스트에서 확인한다.

`SpecCandidates.java`: 상세 후보 정책. 원문을 자르거나 요약하지 않고 빈 값·같은 항목만 빼서 전부(최대 30줄) 돌려준다(`SpecCandidate`). 소재→재질→충전재→용량→무게→크기→치수→색상→구성→제조국→제조자→관리→취급 순으로 앞에 두고(같은 우선순위는 원문 순서), 카드에 들어가는 줄 중 앞의 6줄을 `recommended`, 항목 20자·내용 40자를 넘는 줄을 `tooLong`으로 표시한다. `appearsTogether`는 AI가 고른 쌍이 원문에서 빈칸/콜론으로 이어져 있는지 검사한다.
테스트: `ProductPhotosTest`(대표·기본 종류·순서 검사).

`Brand.java`의 Design.cardStyle은 마지막으로 고른 분위기 이름이다. 광고 도메인 enum에 의존하지 않고 문자열로 보관한다. 기존 생성자와 필드 없는 저장 JSON을 유지한다.

`catalog/domain/ReviewCandidatesTest`: 원문 공백·120/121자·후보 수·중복·null 입력 경계를 확인한다. Brand의 금지 표현은 생성 시 복사하며 `architecture/ObjectDesignTest`가 수정 차단을 확인한다.

`AssetTest`는 분석 전 사진만 AI 결과를 받고, 같은 종류를 사용자가 골라도 이후 AI가 덮지 못함을 검사한다.
