# query — 광고 조회

`AdQueries.java`: 사용자별 목록·상세·버전·최신 여부·검수, 제품 이름·근거와 작업 상태를 모은다. 게시 여부는 PostStatusReader로 읽는다. 서명 URL과 화면 응답 record 조립은 웹 어댑터가 맡는다.

`PublishableAdsQuery.java`: application/api/PublishableAds 구현. 게시 모듈에 요청·결과물·검수만 공개한다.

## 테스트

RequestToPreviewFlowTest·SubjectFlowTest·InstagramFlowTest에서 기존 응답과 게시 흐름을 확인한다.

## 방향별 흐름과 지시문 v2

`AdQueries.java`의 `specsFor`는 사용자 소유 요청의 방향을 읽어 결과물의 편집 칸 제한을 복원한다.
