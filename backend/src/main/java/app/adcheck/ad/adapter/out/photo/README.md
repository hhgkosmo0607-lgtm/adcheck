# photo — 사진 파일·누끼

`StoredPhotoSource.java`: PhotoSource 구현. FileStorage에서 사진 읽기, 누끼본을 원본 옆(`PhotoPaths.cutout`)에 저장·재사용. 배경을 지울 수 없으면 bytes가 null인 이미지로 알린다.

`Cutout.java`: 단색 배경 지우기. 원본은 바꾸지 않는다. CutoutTest로 단색·복잡한 배경을 확인한다. 서비스 설정은 기본 꺼짐 그대로다.
