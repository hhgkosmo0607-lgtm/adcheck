# ui/ad-result — 결과 화면

`/requests/{id}` 화면. 인스타 게시물 모양으로 보여 주고, 고치고, 게시·공유한다.

## 주요 파일

| 파일 | 역할 |
| --- | --- |
| `preview.tsx` | 결과·편집·게시 조립 |
| `brief-questions.tsx` | 되묻기 버튼 |
| `progress.tsx` | 제작 단계 표시 |
| `card-carousel.tsx` | 카드 넘겨보기 (손가락으로 밀기) |
| `copy-editor.tsx` | 문장 직접 고치기·AI로 카드 하나 다시 쓰기·표지 다른 안을 입력칸에 채운 뒤 기존 저장·검수 흐름으로 선택 |
| `photo-picker.tsx` | 카드 사진 바꾸기 (바꿀 카드는 옆으로 넘기지 않고 줄바꿈. 사진이 든 카드만, AI가 뺀 사진도 고를 수 있음. 문장·디자인은 그대로 두고 새 버전). 사진마다 지금 사진·쓰는 카드·안 쓴 사진·AI가 뺀 이유 표시, 표지를 고르면 글 카드 배경·자동 색도 바뀐다고 안내 |
| `version-history.tsx` | 버전 기록·되돌리기 |
| `publish-panel.tsx` | 인스타 게시 (계정 확인 창, 게시 기록) |
| `share-images.tsx` | 폰 공유 창으로 사진 저장·인스타로 보내기 (지원 브라우저만) |
| `preview-details.tsx` | 사용 사진·자동 정리·법규 검수 상세 표시 |

- 태그를 고친 경우만 5개 초과 저장을 막는다. 표지 선택 번호를 저장 요청에 보내고, 사진의 `allowedCards`에 없는 카드는 선택을 막고 이유를 안내한다.

API 호출은 `application/repositories.tsx`의 `useRepositories()`로만 한다. 로그인 상태는 `application/auth/auth-provider.tsx`, 읽기 훅은 `application/shared/use-load.ts`를 쓴다. 화면에서 HTTP·Supabase 구현을 직접 가져오지 않는다.

## 주소별 화면

| 파일 | 하는 일 |
| --- | --- |
| `request-page.tsx` | 제작 상태별 화면 조립; 첫 조회에만 전체 스피너를 표시하고 재조회 중에는 기존 내용을 유지. 재조회 오류는 기존 내용과 함께 표시. 폴링은 use-request-progress. 삭제 범위를 확인하고 성공 뒤 현황판으로 이동 |

`share-images.tsx`의 공유 지원 확인·캡션 복사·파일 공유는 browser 포트로 보낸다. 공유 취소는 안내를 바꾸지 않는다.

- 사진 사용 0장 결과는 글 카드로 만들었다고 안내한다. 제외 사진이 없으면 “사진이 없어 글 카드로 만들었어요”, 모두 제외됐으면 “사진을 넣지 않아 글 카드로 만들었어요”로 구분하고 AI 확인 실패 안내는 숨긴다. 브리프 값과 ‘자동’ 표시는 간격을 두고 줄바꿈한다.

혼합형: `brief-questions.tsx`의 브리프 요약에 "빠진 카드" 줄(서버 `brief.mixedLayout.omitted`의 이유)을 보여 준다. 사진·후기·혜택 자료가 없어 빠진 카드를 결과 화면에서도 알 수 있다.

`preview.tsx`의 사진 안내(`PhotoSummary`)는 혼합형의 빠진 카드와 이유(`brief.mixedLayout.omitted`)를 보여 준다. 사진만 구성(`byOrder`)에서는 "AI가 사진을 확인하지 못해" 안내를 숨긴다. AI 없이 넣었으면 "자동 분류대로"·"표지는 맨 앞 사진"으로 안내한다.

`request-page.test.ts`: 첫 조회·재조회 중 화면 유지, 재조회 실패·복구, 완료·화면 해제 뒤 폴링 정리를 DOM 없는 훅 실행기와 화면 요소 트리로 검사한다. 실제 브라우저 렌더링 시험은 포함하지 않는다.

`preview.tsx`의 `CopyNotices`: 자동 검사를 끝까지 통과하지 못해 서버가 정리한 곳(`content.notices`)을 "확인이 필요한 곳 · 뺀 카드 · 자동으로 고친 곳 · 다듬으면 좋은 문구"으로 묶어 사진 안내 위에 보여 준다 (`domain/shared/notices.ts`). 확인이 필요한 곳이 있으면 테두리를 경고색으로 하고 게시 전에 보라고, 자동 게시하지 않는다고 안내한다. 법규 검수 요약은 처음 만든 버전(GENERATE)의 마지막 검수가 통과가 아니면 "확인 필요"로, 직접 고친 버전이면 "확인 후 저장"으로 쓴다.
