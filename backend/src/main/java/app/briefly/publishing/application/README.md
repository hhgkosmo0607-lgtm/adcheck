# publishing/application

연결·게시 접수·게시 실행·자동 게시·게시 여부 조회. 포트로 바깥 기능을 부른다. PublishHandler는 성공·미루기·영구 실패를 값으로 돌려준다.

| 파일 | 역할 |
| --- | --- |
| `AutoPublisher.java` | 광고의 AfterGenerate 구현. 자동 게시 설정·계정의 게시 가능 여부·마지막 검수 통과·일반 지식 확인·확인이 필요한 곳 없음을 확인한 뒤 게시 접수 |
| `InstagramService.java` | 연결 시작·완료·해제·계정 조회·성격·자동 게시 설정 |
| `PostStatusForAds.java` | 광고의 PostStatusReader 구현. `Post.Status`로 게시 완료 판단 |
| `PublishHandler.java` | 게시·주소 조회·한도 미루기·오류 처리·알림 순서. 인스타 활동 제한은 미루지 않고 실패 안내. 결과가 애매한 오류면 실패·재시도 전에 최근 게시물에 같은 캡션이 있는지 확인해 게시됨으로 처리하여 중복 방지 |
| `PublishText.java` | 광고 결과를 읽어 캡션·광고 표시·해시태그 5개·2,200자·대체 텍스트 조립. PublishTextTest로 확인 |
| `PublishService.java` | 게시 확인·접수·기록 조회. `Content.hasPublishableCardCount`로 2~10장 확인, 중복 상태는 `Post.Status`로 비교 |

- [port/](port)

`AutoPublisher.afterGenerate`와 `PublishService.check`는 `OffsetDateTime.now()`로 읽은 현재 시각을 `IgAccount.canPublish(now)`에 넘긴다. 계정 상태·만료 시각에 따른 게시 가능 조건은 도메인 `IgAccount`가 판단하고, 유스케이스는 그 결과에 따라 자동 게시를 건너뛰거나 게시 요청을 거절한다.

PublishService는 UnitOfWork로 같은 결과물의 게시 접수를 차례로 처리한다. 게시 기록과 작업 등록은 함께 저장하거나 되돌린다. 실제 인스타 호출은 PublishHandler에서 트랜잭션 밖으로 유지한다. ConsistencyTest는 작업 등록 실패 뒤 게시 재시도를 확인한다.
