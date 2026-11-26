# application 테스트

`ReviewFinderTest.java`: 원문에 없는 후보·공백 변형 버리기, 페이지 없음·읽기 실패, AI 실패와 사용량 기록을 검사한다.

`SpecFinderTest.java`: 표 우선·AI 원문 검증·실패 사용량·판매 주소 없음·읽기 실패·소유권·자동 저장 없음.
`PhotoKindFinderTest.java`: AI 답(PRODUCT·DETAIL·SCENE)을 쓰고, 이상한 답·실패·뜻밖의 오류는 기본 규칙으로 올리기를 계속하며 사용량을 성공·실패로 기록하는지 확인한다.

`PhotoKindFinderTest.returnsFocusTogetherWithKindInOneCall`: AI 호출 한 번으로 종류와 위치를 함께 돌려준다.

`AdMaterialFinderTest.java`: 링크·사진 없음, 페이지 읽기 실패, 사진만 추출, 한 번 호출, AI 실패와 MATERIALS 사용량 기록을 확인한다.

`PhotoAnalysisTest.java`: 재시작 후 대기 복구, 종류·초점·상태 저장, 삭제 건너뛰기, 사용자 수정과 분석의 경쟁, 실패 종결, 중복 작업 합치기, 동시 2장 제한·설정 검사.

`PhotoFocusFillerTest.java`: 같은 분석 실행기 대기·저장된 초점 조회, 지워진 사진·로고·기존 초점 처리.

`ManageProductPartsTest.java`: 특징 소유권·사진 삭제 순서·가져오기 소유 확인.

`ReviseFactsTest.java`: 가짜 저장소로 확정·값이 다른 확정 거절·새 값으로 바꾸기·되돌리기의 상태 변화와 잘못된 요청(짝이 아님 400, 상태가 맞지 않음 409, 없는 사실 404).
