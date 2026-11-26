# content — 결과물 고치기

| 파일 | 역할 |
| --- | --- |
| `EditCopy.java` | CopyEdit에 문장·표지 수정을 맡기고 입력 오류 변환·검수·저장·변경 기록 |
| `EditResult.java` | sealed 결과: Saved·NeedsConfirmation·Rejected. 거절·확인은 저장하지 않는다 |
| `Saved.java` | 새 결과물 ID·버전. HTTP 응답 이름도 유지 |
| `RewriteCard.java` | 카드 한 장의 문장만 AI로 다시 쓰기 |
| `SwapPhoto.java` | 사진 카드에 제품이 맞는 사진으로 교체. 후보는 사용자가 정한 사진 순서 그대로 |
| `PhotoChoices.java` | 제외 사진도 포함한 후보·현재 카드·allowedCards 조회. 후보는 사진 순서 그대로 |
| `RestoreVersion.java` | 이미지 재생성 없이 이전 버전을 새 버전으로 복사 (코드가 정리한 곳 안내도 그대로) |
| `ConfirmKnowledge.java` | 일반 지식 확인 상태 저장 |
| `ContentVersions.java` | 공통 재료 조회(브리프는 `fitTo`로 결과 문안의 장수에 맞춤), 이전 디자인 재사용·이미지·검수·새 버전 저장. 코드가 정리한 곳 안내는 사용자가 고치지 않은 칸만 넘긴다 |

저장 거절은 결과 값으로 돌려준다. 웹 어댑터가 기존 422 problems·warnings 본문으로 바꾼다. `CopyResult.knowledge()`의 카드 번호·칸 이름·문장이 같으면 이전 일반 지식 확인을 이어받는다. Clock·IdGenerator를 주입한다.

## 테스트

ContentCoverOptionsTest: 표지 선택·근거 교환·다른 칸 보존·번호 검사.
EditCopyTest: 거절·확인 필요 때 저장 안 함, 경고를 확인하면 미통과 검수 기록과 함께 저장.
RequestToPreviewFlowTest·SubjectFlowTest·ErrorContractTest: 편집·사진·복원·확인·오류 HTTP 계약.

버전 번호 계산·결과물·검수 저장은 UnitOfWork의 요청별 `content:` 잠금 안에서 함께 처리한다. 복원도 같은 잠금을 쓴다. ConsistencyTest는 동시 편집 버전과 검수 실패 시 되돌림을 확인한다. 이미지 저장·렌더링은 트랜잭션 밖이다.

`ContentVersions.java`는 수정·다시 쓰기·재렌더링용 문맥을 만들 때 광고별 후기·혜택 사실과 가격을 다시 조립한다. 다시 그릴 때 `CardImages.forCards(user, …)`에 사용자를 넘겨 위치 없는 예전 사진의 제품 위치를 채운다. 기간이 지난 혜택도 수정·사진 교체·후보 조회·카드 다시 쓰기가 가능하다. 제품·사실 번호·근거 대조는 그대로 유지한다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

누끼 여부는 `Brief.usesCutout`에 맡긴다. `CardImages.renderInput`이 화면 캡처 모드를 포함한 공통 그리기 입력을 조립하고, `ContentFiles.saveCards`가 저장 경로·형식·순서를 정한다. 유스케이스에서 장르 상수와 저장 경로를 다루지 않는다.

## AI 사용량

`ContentVersions.java`는 새 편집 호출만 기록한다. `EditCopy.java`는 거절·확인 대기 검수, `RewriteCard.java`는 다시 쓰기 실패도 기록한다. 성공은 새 content_id, 실패는 이전 content_id에 연결한다.

`RewriteCard.java`는 칸 없는 사진 카드의 다시 쓰기를 거절하며 사진만 표지는 직접 고치도록 안내한다. 캡션·해시태그·표지 직접 수정, 사진 교체, 버전 되돌리기는 기존 저장 흐름을 쓴다. `MinimalContentTest.java`가 네 편집 동작과 사진 계획 보존을 확인한다.

기존 광고 수정·사진 바꾸기·되돌리기는 `CreativeMaterials.applyLook`로 혼합형 자료를 이어받는다. 끝난 혜택도 지난 광고의 편집은 허용한다.

`SwapPhoto`·`PhotoChoices`는 `PhotoRules.replaceable`로 혼합형의 사진 중복·장면 사진 종류를 함께 확인한다.

상세 정보: `ContentVersions`는 편집·되돌리기 때 브리프에 저장된 상세 정보 사본(`MixedLayout.specs`)으로 그림 옵션을 만든다(나중에 제품 상세 정보를 고쳐도 지난 광고의 표는 그대로).
