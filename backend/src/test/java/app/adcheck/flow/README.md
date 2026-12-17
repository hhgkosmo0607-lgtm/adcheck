# flow

`DbCommentsTest.java`: Flyway 적용 뒤 내장 PostgreSQL의 업무 표·칸에 비어 있지 않은 설명이 있는지 확인한다. `flyway_schema_history`와 시스템 표·칸은 제외한다. 새 표·칸에 설명이 빠지면 실패한다.

`RequestToPreviewFlowTest`: 예시 선택의 API→DB→렌더링 옵션→재생성 보존, 사진 없음·사용 장면 없음 거절을 확인한다. 실제 AI와 렌더러는 테스트 대역이다.

`SubjectFlowTest.java`: 여러 제품·주제의 사실과 사진 연결, 카드 수, 저장·버전을 확인한다.
`ErrorContractTest.java`: API 실패의 상태와 사용자에게 전달하는 오류 응답을 확인한다.

`RequestToPreviewFlowTest.java`는 후기 사용 확인·다른 제품 자료 거부·저장 왕복과 혜택 소수 금액·지난 기간 거부·조건 보존도 검사한다. 이 자료의 실제 AI 문장 품질을 검사하는 테스트는 아니다.

`RequestToPreviewFlowTest.java`: 편집·카드 다시 쓰기·버전 복원 시험을 선택 없음과 choice-v1 두 경우로 실행. 다시 만들기의 choice-v1 시험도 유지.

`RequestToPreviewFlowTest.java`: 후기 API의 choice-v2 121자 오류 문구·120자 생성과 choice-v1 300자 생성을 검사한다.

`RequestToPreviewFlowTest.java`는 단일 제품의 혼합형 기본과 여러 패션 제품의 룩북형 복귀를 검사한다. 옵션 전달·기억 시험은 소개형(사진 전부)과 혼합형(역할에 맞는 사진만)으로 나누며 조회 응답의 `mixedLayout.omitted`도 확인한다.

`RequestToPreviewFlowTest.productSpecsAreSavedAndDrawnAsEnteredOnMixedSpecCard`: 상세 정보 저장·조회(앞뒤 빈칸 지움), 7줄·빈 내용·항목 21자·내용 41자 400, 남의 제품 404, 혼합형 카드 순서에 SPEC·렌더러에 입력 그대로의 표, 제품을 고쳐도 지난 브리프 사본 유지, 비우면 다음 광고에서 상세 카드가 빠지고 이유 표시. V19 마이그레이션은 내장 DB에서 적용된다. 옵션 시험의 빠진 카드 목록에는 SPEC이 포함된다.

`PhotoOrderFlowTest.java`: 업로드 즉시 기본 종류·PENDING 저장, 뒤 분석의 종류·초점·AI 상태·실패 기본값·PHOTO_KIND 사용량, 사용자 종류와 늦은 AI 결과의 조건부 저장, 사진/제품/계정 삭제·숨김 제외, 특징 찾기는 기다리지 않고 광고 제작 작업만 시작 전 분석 대기, 순서 바꾸기 API(정상·빠짐·중복·빈 목록 400, 남의 사진·제품 404)·새 사진은 맨 뒤·썸네일은 맨 앞·지워도 순서 유지, V20 마이그레이션의 올린 순서 번호 매기기, 맨 앞 사진이 소개형·혼합형 표지가 되고 순서를 바꾸면 표지가 바뀌는지, 혼합형도 사진 AI를 부르는지 확인한다.

`RequestToPreviewFlowTest.mixedCountRejectsOutsideMaterialRangeAndKeepsSelection`은 혼합형 자료 범위 밖 요청의 400 응답과 선택 장수·자동 장수 보존을 확인한다.

`PhotoUploadLimitTest.java`: 큰 파일·중첩 multipart 오류의 413 안내, 제품·주제 사진의 짧은 변 400px 경계, 작은 로고 허용·WebP 크기 검사 생략을 확인한다.

`PhotoOrderFlowTest.focusSurvivesUploadImportStorageAndAdConversion`: 직접 올린 사진과 가짜 판매 링크 사진의 피사체 위치를 저장·다시 읽기·API 응답·단일/여러 제품 광고 재료까지 확인한다. 위치가 없는 기존 호출도 확인한다.

장수 반영·사진 배치·문장 편집·사진 변경 시험은 내용 카드를 채울 사실을 충분히 등록한다. 단일 제작 대상의 두 입력 경로는 같은 자동 장수로 조립되며, 정보형은 제품 사실이 하나여도 일반 지식 카드 수를 유지한다.

`RequestToPreviewFlowTest.java`는 빈 문자열·공백 대상 요청이 누구나로 저장되고 제품의 대상은 유지되는지 검사한다. 대상 항목을 생략한 기존 요청의 제품·브랜드 기본값도 검사한다.

`SubjectFlowTest.java`는 제품 직접 요청·단일 제품 통합 요청·주제 요청 뒤 브랜드 최근 사용순과 다른 사용자 요청 거절을 확인한다. V26 SQL 전체를 임시 표에 적용해 최근 요청 시각 채우기·미사용 null·사용자 범위를 검사한다.
`AdMaterialsFlowTest.java`: 판매 링크가 있는 제품으로 광고를 만들면 페이지 읽기·FACTS 호출이 한 번 일어나고 카피 입력에 자동 참고 재료가 전달되는지 확인한다. 판매 페이지와 렌더러는 가짜이며 AI는 호출을 기록하는 `DemoLlmClient`다.

`BrandAdDeleteTest.java`: 광고 모든 버전·게시 완료·하위 줄·실제 로컬 파일 삭제, 브랜드의 숨긴 제품·로고·주제 사진·사진 파생 파일·인스타 연결/대기/이력 삭제, 다른 브랜드 보존, 남의 것/없는 것 404, 제작·게시 QUEUED/RUNNING 및 옛 버전 게시 대기 409, 브랜드 전체 롤백, DB 커밋 뒤 파일 삭제와 파일 실패 시 성공·계속 정리, AI 비용 기록과 SET NULL을 확인한다. 14개 사례이며 외부 서비스는 호출하지 않는다.

`PageFlowTest.java`: 블로그 글·상세페이지(page 모듈) API 전체. 가짜 AI(`DemoPageAi`)와 가짜 `PagePainter`로 요청 202 → 작업 → 조회(구역·블록·사실 번호·사실 목록·검수 결과) → 목록 → 블록 고치기(틀린 숫자는 NUMBER와 suggest, 고치면 통과)·지우기 → 내보내기(md·html, 미통과 409, 모르는 형식 400) → 삭제, 상세페이지의 사진 주소·코드가 채운 구매 안내·이미지 서명 주소·고친 뒤 다시 그리기, 실패 뒤 다시 만들기, 잘못된 요청 400·404·401, 다른 사용자 404.

`StoreFlowTest.java`: 내 저장소 흐름(docs/store-flow.md)의 API 전체. 가짜 AI(`DemoDocumentAi`·`DemoPageAi`)와 가짜 `PagePainter`로 ① 문서 202 → 작업 → 확정 대기 사실(출처·위치·인용) → 확정 대기는 글에 못 씀(400·사실 수·글의 사실 목록) → 확정·409와 clashes → adopt → 이전 값이 든 받은 글·만든 글의 RETIRED_VALUE와 suggest → restore → 삭제로 버리기 ② 문서 삭제 시 확정한 사실까지 삭제·원본 파일 삭제, 받지 않는 형식 400·30MB 초과 413·깨진 PDF는 FAILED ③ 필수 고지 저장, 고른 사실만 든 블로그와 NOTICE 블록, 지우면 MISSING_NOTICE, 상세페이지 구매 안내의 고지와 그림 ④ 받은 글 검수(숫자·최상급·작업 메모·광고 표시, 2만 자·빈 글 400) ⑤ 판매 페이지 후보의 출처 저장 ⑥ 새 API 전부 다른 사용자 404.

`PhotoUploadLimitTest.photoOver15MbIsRejectedEvenThoughDocumentsMayBeLarger`: multipart 한도를 문서에 맞춰 30MB로 올린 뒤에도 사진은 15MB에서 413인지 확인한다.

`SupabaseDirectAccessTest.java`: Supabase처럼 auth 스키마·anon·authenticated 역할과 "새 표는 두 역할에 허용" 기본 권한을 흉내 낸 별도 PostgreSQL에, 슈퍼유저가 아닌 마이그레이션 역할로 V1부터 끝까지 적용한다. V35 뒤에 다른 역할이 가진 표를 public에 만들어 두고, V36이 그 표를 건드리지 않고 성공하는지, 우리 표가 V36 목록에서 빠지지 않았는지(V36까지만 적용했을 때 열린 표·RLS가 꺼진 표가 없는지), 로그인한 사용자(authenticated)로 주요 표의 select·insert·update·delete와 나중에 만든 표·시퀀스가 모두 거절되는지 본다. V36 뒤 마이그레이션이 두 역할에 정책·권한을 다시 열면 실패한다.

`RestoreRunbookTest.java`: docs/deploy.md 6장 "되살리기"의 SQL을 문서에서 그대로 꺼내 V1부터 끝까지 적용한 DB에서 돌린다. 게시·광고 만들기를 멈추고 자동 게시를 끈 뒤, 이미 올라간 게시만 닫고, 나머지는 원래 실행 시각으로 되돌리고, 자동 게시를 원래대로 켜는지 본다.
