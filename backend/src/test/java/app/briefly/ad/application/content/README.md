# 테스트

## AI 사용량

`ContentUsageTest.java`는 편집 성공·렌더링 실패에 새 호출만 기록하는지 확인한다. 공통 그리기 입력은 실제 `CardImages.renderInput`으로 조립하고 외부 호출만 가짜로 둔다. 기존 ConsistencyTest·EditCopyTest도 기록부 포트가 있는 생성자에 맞춘다.

`MixedContentTest.java`: 생활 장면 직접 수정·다시 쓰기·사진 교체·버전 되돌리기가 역할·문안·사진을 보존하는지 확인한다.

`ContentFilesTest.java`는 기존 사용자·결과물별 카드 경로, 두 자리 카드 번호·순서·JPEG 형식과 빈 목록 처리를 확인한다.
