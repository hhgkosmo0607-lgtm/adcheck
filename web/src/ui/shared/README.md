# ui/shared — 공통 화면 부품

| 파일 | 하는 일 |
| --- | --- |
| `index.tsx` | 버튼·입력칸·카드·오류·진행 표시와 cx |
| `confirm.tsx` | 확인 창 Provider와 useConfirm |
| `use-sortable.ts` | 끌어 놓기 순서 바꾸기 훅. 마우스(6px 움직이면 시작)·터치(200ms 누른 뒤, 그 전에 움직이면 스크롤)·키보드(←/→). 끄는 동안 미리 순서를 보여 주고 놓을 때 한 번 `onMove(from, to)` |
| `site-header.tsx` | 공통 머리글·메뉴·로그인 연결. 반투명·흐림 효과 없이 단색 배경 (아래 내용이 움직일 때 깜빡이지 않게) |

화면 동작은 application 포트로 연결한다. effect 콜백은 중괄호 본문을 쓰고 정리 함수만 반환한다.
확인: `cd web && npx tsc --noEmit && npm run lint`.

`confirm.tsx`의 Escape 키 구독은 browser 포트가 맡고, 창이 닫히면 구독을 해제한다.

- 계정 메뉴는 이메일 → 로그아웃 → AI 계정 연결 → 계정 삭제 순서로 표시한다.

`delete-button.tsx`: 삭제 확인·중복 클릭 차단·처리 중 표시·서버 오류 안내·성공 콜백. 광고와 브랜드 확인 문구에 삭제 범위, 되돌릴 수 없음, 인스타 게시물 유지, 진행 중 삭제 불가를 알린다. `delete-button.test.ts`가 취소·삭제 완료 뒤 갱신·중복 클릭·409 오류와 재시도를 검사한다.
