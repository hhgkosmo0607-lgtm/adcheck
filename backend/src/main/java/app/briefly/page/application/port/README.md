# port — 글이 바깥에 시키는 일

| 파일 | 역할 | 구현 |
| --- | --- | --- |
| `PageStore.java` | 글 저장·조회·목록·삭제 (사용자 것만) | `adapter/out/persistence/PageRepository` |
| `PageWriterAi.java` | 쓰기(`write`)·걸린 블록 다시 쓰기(`repair`)·의미 검수(`review`). 호출마다 사용량을 함께 돌려준다 | `adapter/out/ai/PageWriter` |
| `PagePainter.java` | 상세페이지를 폭 860px JPEG 여러 장으로 | `adapter/out/render/DetailRenderer` |
| `PageFiles.java` | 상세페이지 이미지 바꿔 저장(`{userId}/pages/{pageId}/detail-01.jpg`), 제품 사진 읽기 | `adapter/out/storage/StoredPageFiles` |

작업 등록·사용량 기록·삭제 뒤 파일 정리는 `shared.application.port`의 `JobScheduler`·`AiUsageStore`·`DeletedFiles`를 쓴다.
