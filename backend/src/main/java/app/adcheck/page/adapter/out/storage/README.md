# storage — 상세페이지 파일

`StoredPageFiles.java`: `PageFiles` 구현. 이미지를 그릴 때마다 새 폴더 `{userId}/pages/{pageId}/{시도}/detail-01.jpg`부터 차례로 저장한다 (`write`). 예전 이미지는 글 저장이 성공한 뒤 `PageImages.settle`이 `delete`로 지운다. 저장하지 못했으면(다른 서버가 작업을 회수) 이번에 그린 것만 지운다. 그래서 늦게 깨어난 서버가 지금 글의 이미지를 지우거나 덮어쓰지 않고, 장수가 줄어도 예전 장이 남지 않는다. 제품 사진은 저장 경로로 읽는다. 글을 지우면 `shared`의 `DeletedFiles`가 같은 폴더를 지운다.

화면에는 카드 이미지와 같이 `SignedUrls`의 서명 주소(`/api/public/files/...`)로 나간다.
