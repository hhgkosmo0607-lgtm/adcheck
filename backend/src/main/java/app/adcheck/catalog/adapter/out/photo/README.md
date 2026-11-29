# catalog/adapter/out/photo — 사진 읽기와 크기 확인

`StoredPhotoReader.java`는 PhotoReader 구현이다. 로고를 빼고 사용자가 정한 순서대로(맨 앞이 대표) 최대 15장을 FileStorage에서 읽는다. platform/image/ImageShrink로 줄여 AI에 넘긴다. 광고의 CardImages나 PhotoPlanner는 부르지 않는다. 장점 찾기 API 흐름·ImageShrinkTest로 확인한다.

`ImageIoInspector.java`는 ImageInspector 구현이다. ImageIO로 JPEG·PNG 크기를 읽고 WebP·읽기 실패는 null로 돌려준다. 후보 크기·비율·중복과 저장 여부는 PhotoImporter가 정한다. `ImageIoInspectorTest`로 크기와 읽기 실패·WebP 예외를 확인한다.
