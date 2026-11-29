# ui/shared — 공통 화면 부품

| 파일 | 하는 일 |
| --- | --- |
| `index.tsx` | 버튼(`size="sm"`는 좁은 곳용 36px, 기본 44px)·입력칸·카드·오류·진행 표시와 cx. 주 단추(파랑 채움)는 한 화면에 하나만 쓴다 |
| `logo.tsx` | 글자 로고 (파란 네모 체크 + 서비스 이름) |
| `app-sidebar.tsx` | 로그인 뒤 왼쪽 메뉴. 넓은 화면(lg 이상)은 고정 사이드바, 좁은 화면은 위 막대 + `<dialog>` 서랍(Esc로 닫히고 초점이 메뉴 단추로 돌아옴). 메뉴 목록과 현재 위치 판단은 `domain/shared/navigation.ts` |
| `confirm.tsx` | 확인 창 Provider와 useConfirm |
| `tabs.tsx` | 탭 줄(`Tabs`)과 패널(`TabPanel`). 좁은 화면에서는 옆으로 밀고, ←/→로 옆 탭으로 옮긴다. 제품 저장소와 만들기 결과가 쓴다 |
| `shop-switcher.tsx` | 지금 브랜드를 고르는 작은 칸. 브랜드가 하나면 그리지 않는다 |
| `make-steps.tsx` | 만들기 단계 표시(1 제품 · 2 내용 구성 · 3 결과물). 지나온 단계는 눌러서 돌아간다 |
| `fact-source.tsx` | 사실의 출처 표시. 누르면 원문 인용·근거·주소를 펼친다. 사실 목록과 만들기 2단계가 쓴다 |
| `use-sortable.ts` | 끌어 놓기 순서 바꾸기 훅. 마우스(6px 움직이면 시작)·터치(200ms 누른 뒤, 그 전에 움직이면 스크롤)·키보드(←/→). 끄는 동안 미리 순서를 보여 주고 놓을 때 한 번 `onMove(from, to)` |
| `credits-meter.tsx` | 왼쪽 메뉴 아래 "이번 달 남은 횟수"(제작 크레딧). 화면을 옮길 때마다 다시 읽고, 못 읽으면 그리지 않는다. 문구는 `domain/account/credits.ts` |
| `site-header.tsx` | 로그인 전 소개 화면의 위 막대: 로고와 로그인만 (메뉴 없음) |

화면 동작은 application 포트로 연결한다. effect 콜백은 중괄호 본문을 쓰고 정리 함수만 반환한다.
확인: `cd web && npx tsc --noEmit && npm run lint`.

`confirm.tsx`의 Escape 키 구독은 browser 포트가 맡고, 창이 닫히면 구독을 해제한다.

- 사이드바 아래는 이번 달 남은 횟수 → 이메일 → 브랜드 설정 → AI 연결 → 로그아웃 → 계정 삭제 순서로 표시한다. 서랍 안에서 계정 삭제·로그아웃을 누르면 서랍부터 닫는다 (확인 창이 서랍 뒤에 가리지 않게).
- 색은 `app/globals.css`의 토큰만 쓴다: `accent`(파랑)·`accent-strong`(올렸을 때)·`tint`(고른 것·현재 위치)·`wash`(옅은 회청색 배경)·`line`·`ink`·`muted`, 상태 색 `ok`·`warn`·`bad`는 검수 뜻으로만. 모서리는 `rounded-lg`(8px, 단추·입력)와 `rounded-2xl`(12px, 카드) 두 가지.

`delete-button.tsx`: 삭제 확인·중복 클릭 차단·처리 중 표시·서버 오류 안내·성공 콜백. 광고와 브랜드 확인 문구에 삭제 범위, 되돌릴 수 없음, 인스타 게시물 유지, 진행 중 삭제 불가를 알린다. `delete-button.test.ts`가 취소·삭제 완료 뒤 갱신·중복 클릭·409 오류와 재시도를 검사한다.
