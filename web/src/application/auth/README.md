# application/auth — 로그인 포트와 상태

| 파일 | 역할 |
| --- | --- |
| `ports.ts` | `AuthGateway`·`Session`. 로그인·가입·로그아웃·갱신·아이디 저장·자동 로그인 계약 |
| `auth-provider.tsx` | 주입받은 gateway로 세션을 읽는 `AuthProvider`·`useAuth()` |

Supabase·개발용 로그인·브라우저 저장 방법은 모른다. 구현은 `app/providers.tsx`에서 넣는다.
확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.

`consent.ts`: 동의 값·필수 확인·임시 저장 포트와 서버 확인 → 기억한 동의 저장 순서. `use-consent.ts`: 화면에 동의 확인·기억 동작을 주는 훅. 저장 방식은 모른다.
