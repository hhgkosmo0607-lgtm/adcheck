# catalog/adapter/out/files — 사진 파일

`ImageUploads.java`는 PhotoFiles 구현이다. domain/PhotoRules로 형식을 확인하고 platform/storage/FileStorage에 사용자 경로로 저장한다. 임시 주소는 SignedUrls로 만든다. 크기 제한은 기존 multipart 설정과 도메인 규칙을 사용한다. API 사진 업로드·삭제 흐름 테스트로 확인한다.

`StoredDocumentFiles.java`: 자료 문서 원본을 `{userId}/products/{productId}/documents/{문서 ID}.{확장자}`에 둔다. 밖으로 내주는 주소는 만들지 않는다.
