# write — 기획·검수 결과

| 파일 | 역할 |
| --- | --- |
| `CopyEdit.java` | 칸 바꾸기·태그 정리·표지 다른 안과 근거 교환. 입력 오류는 IllegalArgumentException으로 반환 |
| `Plan.java` | 카드별 기획과 표지 훅. 카드 목록과 각 카드의 사실 번호는 생성 시 복사 |
| `ReviewRound.java` | 검수 한 번의 문제와 결과 |
| `EngineResult.java` | 완성한 카피·기획·검수·사용량·코드가 정리한 곳(`notices`) |
| `EngineFailure.java` | 재시도와 코드 정리로도 완성하지 못함. 메시지는 사용자에게 보일 쉬운 말, 문제·검수·사용량은 기록용 |

흐름은 `ad/application/write/CopyEngine`, AI 호출·해석은 `ad/adapter/out/ai/PromptCopyAi`에 둔다. `ad/application/write/CopyEngineTest`로 확인한다.

`CoverHook.java`: 후보 유형 7가지와 생성 힌트. `CoverCandidate.java`: 후보·네 기준 점수·합계·근거 유효성, 표지 교체 사본. 점수와 후보는 저장·API 규격에 넣지 않는다.

`CopyNormalizer.java`: 카드 번호·사진 종류·일반 지식 표시·상세 카드 칸·사실 번호·해시태그를 정리하고 표지 다른 안을 검사한다. `CatalogCardCopy.java`: 사진만 구성의 표지에 카탈로그 이름을 유니코드 문자 수 상한에 맞춰 넣고 나머지는 빈 사진 카드로 만든다.

`SlotRepairPlan.java`: 지적된 칸·캡션·해시태그의 수정 범위와 AI 요청 줄을 만든다. 허용된 답만 반영하며, 일반 지식 오류를 근거 있는 사실로 고친 경우 표시를 내린다. `Change`·`Changes`는 AI 포트에 의존하지 않는 불변 입력이다. `ad/application/write/CopyEngineTest`·`SpecCardCopyTest`가 정규화·수정 범위·표지 후보·일반 지식 표시를 확인한다.

`EngineResult`의 검수·사용량·안내와 `ReviewRound`의 문제 목록은 생성 시 복사한다. null을 받던 목록은 null을 유지한다. 컬렉션 수정 차단은 `architecture/ObjectDesignTest`, 중첩 기획은 `ad/domain/DomainOwnershipTest`가 확인한다.

`FactReferences.java`는 사실 낱말의 겹침을 세어 장점 칸의 빠진 사실 번호를 보완한다. 근거 있는 사실 중 가장 많이 겹치는 것을 고르며 여러 제품의 사실 소속도 지킨다. 목록에 없는 번호는 문장을 바꾸지 않고 지운다. `CopyNormalizer.normalize(raw, brief, ctx)`가 전체 작성·부분 수정·카드 다시 쓰기의 정규화를 맡고, 혼합형은 이후 `MixedFlow.keepFeatureFacts`(`new MixedFlow(brief)`)의 정해 둔 사실 규칙을 따른다. `CopyRelaxTest`로 확인한다.
