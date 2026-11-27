# application — 화면 동작과 포트

화면이 쓰는 저장소 인터페이스·로그인 상태·긴 상태 흐름의 훅을 둔다. 구현은 모르고 포트 타입만 받는다.

| 파일·폴더 | 하는 일 |
| --- | --- |
| `repositories.tsx` | `RepositoriesProvider`·`useRepositories()`. 기능별 저장소 포트를 컨텍스트로 전달 |
| `auth/` | `AuthGateway`와 로그인 세션 컨텍스트 |
| `shared/` | 자료 불러오기 훅·지금 브랜드 훅(`use-shop.ts`)·오류·생성 타입 별칭·사진 색 포트 |
| `brand/` | 브랜드·로고·인스타 연결 포트 |
| `product/` | 제품·사실·사진·문서·받은 글 검수 포트, 사실 목록 동작·문서 진행 조회 훅 |
| `request/` | 광고 요청·되묻기·다시 만들기·버전 포트 |
| `ad-create/` | 광고 만들기 입력·제출 훅 |
| `content/` | 결과물 고치기·사진 교체·공유·내려받기·게시 포트 |
| `account/` | 가입 동의·계정 삭제 포트 |
| `genre/` | 장르 목록 포트 |
| `page/` | 블로그 글·상세페이지 포트, 진행 조회·여러 글 진행 조회(만들기 결과 탭)·블록 고치기·내보내기 훅 |

## 규칙·테스트

- domain·application만 가져온다. 생성 API 규격(`api/schema.d.ts`)은 화면 계약으로 보고 `import type`만 허용한다 (CA-6 예외).
- infrastructure·옛 features·shared와 Supabase·HTTP 구현을 가져오지 않는다.
- 구현은 `app/providers.tsx`에서 주입한다. 로그인은 `useAuth().gateway`, 기능 API는 `useRepositories()`로 꺼낸다.
- `cd web && npx tsc --noEmit && npm run lint && npm test`.

ui·application·domain에서 localStorage·sessionStorage를 직접 쓰지 않는다. 저장과 브라우저 기능은 `repositories.tsx`로 주입받는 `pendingConsent`·`browser` 포트를 쓴다.
