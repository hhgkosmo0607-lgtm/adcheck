# storage — 카드 이미지 저장

`StoredContentFiles.java`: ContentFiles 구현. platform/FileStorage에 이미지 저장을 넘긴다. 경로는 기존처럼 사용자 ID/contents/결과물 ID/card-번호.jpg다.

## 테스트

RequestToPreviewFlowTest·SubjectFlowTest: 제작·편집 후 이미지 경로와 내려받기.
