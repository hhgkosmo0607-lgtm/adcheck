# catalog/application/port — 바깥 연결 계약

| 파일 | 역할 |
| --- | --- |
| BrandStore.java | 사용자별 브랜드·로고·제품 사진 저장과 조회. 제품 사진은 순서대로(`productPhotos`), 순서 바꾸기(`reorderPhotos`) |
| ProductStore.java | 사용자별 제품·장점 저장과 조회 |
| PhotoAnalysisStore.java | 분석 전 사진 식별자 조회·삭제/숨김 제외·사용자 범위 조회·분석 전일 때만 결과 저장 |
| PhotoFiles.java | 파일 저장·읽기·삭제·임시 주소, 업로드 입력과 저장 결과 |
| SalesPageReader.java | 판매 페이지 글·사진 주소·이미지 읽기, 실패 이유. `readReviews`는 후기 찾기용(늘 브라우저로 읽기) |
| FactSuggesterAi.java | AI 장점 후보, 출처·근거·인용·경고(판매 페이지 표현 주의)와 실패 계약 |
| ImageInspector.java | 사진 크기 읽기. 읽을 수 없는 형식은 null |
| PhotoReader.java | 저장된 제품 사진을 순서대로 읽고 AI 입력 크기로 줄이기 |
| PhotoKindAi.java | 사진 한 장의 종류(PRODUCT·DETAIL·SCENE) 붙이기. Judged(종류·선택 피사체 위치·사용량, 알아듣지 못하면 빈 종류). 위치는 shared.domain.PhotoFocus. Failed는 실패 전 사용량 |

구현은 adapter/out, 조립은 config. 업무 계층에 스프링·파일 저장소·AI 공급자 타입을 넘기지 않는다. 구조 테스트 A2·A3로 확인한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

## AI 사용량

`FactSuggesterAi.java`는 Suggested(후보·사용량)와 Failed(실패 전 사용량)를 돌려준다.

`ReviewSuggesterAi.java`는 판매 페이지 후기 원문 후보와 호출 사용량을 돌려준다. 실패해도 이미 받은 사용량을 보존한다.

`ProductStore.setSpecs`: 제품 상세 정보(항목·내용 최대 6줄, `ProductSpecs`)를 통째로 바꾼다.

`SalesPageReader.Result.specs`: AI 없이 읽은 상세 줄 원문 전부(`SpecLine` 목록, 고르기는 `SpecCandidates`). 기존 두 인자 생성자는 빈 후보를 넣는다. `SpecSuggesterAi.java`는 상세 후보 AI 포트이며 실패 때도 usages를 보존한다.

`BrandStore.addAsset`는 선택 피사체 위치를 종류와 함께 저장한다. 위치 없는 기존 호출은 null을 저장한다. `setAssetFocus`는 위치가 아직 없는 사진에만 위치를 저장한다 (기존 호출 호환).

`BrandStore.touch`는 사용자 범위 안에서 브랜드의 최근 광고 요청 시각을 갱신한다.
`FactSuggesterAi`·`SalesPageReader`·`PhotoReader`는 자동 광고 재료 수집에서도 사용한다. 자동 수집은 후보를 사실로 저장하지 않고 참고 문장으로 전달하며, 모델 선택과 지시문은 기존 FACTS를 사용한다.

`BrandStore.addProductPhoto`는 제품 줄을 잠가 한도·기본 종류·순서를 함께 정한다. `setAssetKind`는 `Asset.withUserKind`로 사용자 상태를 저장한다.

`BrandDataEraser.java`: 브랜드 소유권·진행 작업 검사와 하위 DB 데이터 삭제를 한 트랜잭션으로 묶고 지울 폴더를 반환한다.

`ProductStore`: `facts`는 모든 상태를 돌려준다. `addFact(user, product, draft, documentId)`가 상태·출처·문서 연결과 함께 번호를 매겨 저장하고(기존 4인수 호출은 확정·직접 입력), `factProduct`는 사실이 속한 제품(남의 것은 비어 있음), `saveFactState`는 상태와 대신한 사실만 바꾼다.

`DocumentStore.java`(문서 저장·목록·상태·삭제), `DocumentFiles.java`(원본 저장·읽기·삭제와 경로 규칙), `DocumentReader.java`(형식별 쪽 글 뽑기, 읽을 수 없으면 `Unreadable`), `DocumentFactAi.java`(쪽 묶음 → 사실 후보와 사용량).
