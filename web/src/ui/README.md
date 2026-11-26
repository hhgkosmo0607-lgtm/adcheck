# ui — 화면 조각

화면 표시와 입력 연결을 맡는다. 긴 상태 흐름은 application 훅에 둔다. app의 주소별 page.tsx는 이 컴포넌트를 조립한다.

| 폴더 | 하는 일 |
| --- | --- |
| `auth/` | 로그인 화면·로그인 후 틀·가입 동의 |
| `brand/` | 브랜드 목록·설정·인스타 연결 결과 |
| `product/` | 제품 화면·사진·장점 |
| `ad-create/` | 광고 만들기 화면과 입력 부품 |
| `ad-result/` | 제작 진행·결과·문장 고치기·게시·공유 |
| `home/` | 소개 화면·현황판·광고 카드 띠 |
| `page/` | 블로그 글·상세페이지 결과 화면 |
| `shared/` | 공통 버튼·확인 창·머리글 |

## 규칙·확인

- ui·application·domain만 가져온다. 생성 API 규격은 `import type`만 허용한다 (CA-6 예외).
- infrastructure 구현은 `app/providers.tsx`가 포트에 연결한다. 사진 색 읽기도 `useRepositories().photoColors`로 받는다.
- `useEffect` 콜백은 중괄호 본문으로 쓴다. 실행 결과나 Promise를 그대로 반환하지 않는다. 정리가 필요하면 본문에서 정리 함수만 반환한다 (`copy-editor.tsx`의 scrollIntoView 주석 참고).
- `cd web && npx tsc --noEmit && npm run lint && npm test && npm run build`.

`account/`는 OpenRouter AI 계정 연결·상태·해제 화면이다.
