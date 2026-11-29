# storage — 상세페이지 파일

`StoredPageFiles.java`: `PageFiles` 구현. 이미지를 `{userId}/pages/{pageId}/detail-01.jpg`부터 차례로 저장한다. 다시 그릴 때는 폴더를 비우고 새로 쓴다 (장수가 줄어도 예전 장이 남지 않게). 제품 사진은 저장 경로로 읽는다. 글을 지우면 `shared`의 `DeletedFiles`가 같은 폴더를 지운다.

화면에는 카드 이미지와 같이 `SignedUrls`의 서명 주소(`/api/public/files/...`)로 나간다.
