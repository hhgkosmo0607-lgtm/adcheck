# port

`AdNotifier.java`: 광고 완성·실패 알림(notification의 PushNotifications 구현).

`AfterGenerate.java`: 자동 게시 등록 여부(publishing의 AutoPublisher 구현).

`PostStatusReader.java`: 요청·결과물 게시 여부(publishing의 PostStatusForAds 구현).

`CatalogReader.java`: 광고용 원본 AdMaterials·AdBrand·AdProduct·AdFact 조회, 기본 context 메서드에서 도메인 조립 호출(`catalog/application/CatalogForAds` 구현).

`CatalogWriter.java`: 제품 타깃·장르·최근 사용·근거와 브랜드 말투·옵션 기억, 브랜드 최근 사용(`touchBrand`, 브랜드 목록 정렬용)(같은 구현).

스프링 없이 광고 domain 값·UserId·UUID 등을 쓴다. 저장 → 자동 게시 → 알림 → 작업 완료 순서를 지킨다. 기존 흐름 테스트로 확인한다.

## AI·사진·그리기

| 파일 | 역할 |
| --- | --- |
| `CopyAi.java` | 기획·카피·검수·부분 수정·줄이기·카드 다시 쓰기의 해석된 값. 카드 다시 쓰기는 CardCopy, 검수는 Problem 목록, 부분 수정·줄이기는 CopyChanges·SlotChange. AI 응답 DTO는 어댑터 안에 둠 |
| `AiReply.java` | 해석된 값과 사용량 |
| `AiFailure.java` | 호출·해석 실패, 실패 사용량과 기존 재시도·사용자 안내 보존. BadAnswer는 읽기 실패 |
| `BriefReaderAi.java` | 요청 문장 → 브리프 항목 |
| `PhotoPickerAi.java` | 카드별 사진 선택과 사용량(PhotoPlan) |
| `DesignerAi.java` | 디자인·걸린 카드 고치기, 사용량은 호출 전 받은 목록에 기록 |
| `PhotoSource.java` | 사진 파일 읽기·누끼본 캐시 |
| `PhotoFocusFinder.java` | 제품 위치가 없는 예전 사진의 위치를 찾아 저장 (카탈로그의 `PhotoFocusFiller`가 구현) |
| `CardPainter.java` | 기본 틀·AI 디자인으로 그리기와 검사 결과 |
| `RenderException.java` | 그리기 실패 |

CopyEngineTest·PhotoPlannerTest·CardMakerTest와 기존 API 흐름 테스트로 확인한다.

## 저장

| 파일 | 역할 |
| --- | --- |
| `AdRequestStore.java` | 사용자별 요청·브리프·상태 저장과 조회 |
| `ContentStore.java` | 결과물·검수·버전·지식 확인 저장과 조회. 결과물은 코드가 정리한 곳 안내(`CopyNotice`)도 함께 저장 |
| `ContentFiles.java` | 새 카드 이미지 파일 저장. `saveCards`가 사용자·결과물별 `card-%02d.jpg` 경로와 JPEG 형식·순서를 정함 |

## AI 사용량

`BriefReaderAi.java`의 Read는 추출 값·사용량·성공 여부를 돌려준다. JSON을 못 읽은 호출도 상위에서 기록한다.

## 방향별 흐름과 지시문 v2

`PhotoPickerAi.java`는 방향을 받는 기본 메서드를 제공한다. 기존 2인자 구현과 가짜 AI는 그대로 쓸 수 있다.

`CopyAi.Draft`는 원래 카피와 점수를 포함한 표지 후보를 함께 돌려준다. `draft`의 기본 구현은 기존 `copy`에 위임하며 후보를 비운다. `reviewCovers`는 서로 독립된 표지를 후보 번호로 한 번에 검사한다.

`CatalogReader.advertisingMaterials`는 광고 생성용 참고 재료를 읽는 포트다. 사용자·요청·광고 문맥을 받아 실패하면 빈 목록을 돌려준다. 카탈로그 구현은 `AdMaterialFinder`에 수집을 맡긴다.

`RequestDataEraser.java`: 소유권·진행 작업 확인과 요청 DB 삭제를 한 트랜잭션으로 묶고 지울 결과물 폴더를 반환한다. 브랜드 삭제에서도 이 포트를 사용한다.

`CatalogReader.finishPhotoAnalysis`는 뒤에서 아직 분석 중인 제품 사진을 마저 분석한다. 광고 제작 작업만 부르고 화면 요청에서는 부르지 않는다 (기본은 아무것도 하지 않음). `unanalyzedPhotos`는 그 뒤에도 분석 전인 사진(기다리는 사이 새로 올린 사진)을 알려 주고, 광고 제작은 그 사진을 재료에서 뺀다. `ContentStore.linkJob`·`madeBy`는 결과물을 만든 작업을 적고 찾는다 (같은 작업이 다시 돌면 새로 만들지 않는다).
