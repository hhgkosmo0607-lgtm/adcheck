# infrastructure — 바깥 기능 연결

application 포트를 HTTP·Supabase·브라우저 저장으로 구현한다. 화면은 이 폴더를 직접 가져오지 않는다.

| 폴더 | 하는 일 |
| --- | --- |
| `browser/` | 사진 읽기·canvas 픽셀·추천 색 포트 구현 |
| `http/` | openapi-fetch·인증 헤더·401 갱신·오류·파일 올리기와 내려받기 |
| `auth/` | Supabase·개발용 로그인, 토큰 갱신·브라우저 세션 저장 |
| `brand/` | 브랜드·로고·인스타 연결 저장소 구현 |
| `product/` | 제품·장점·사진 저장소 구현 |
| `request/` | 광고 요청·되묻기·다시 만들기·버전 저장소 구현 |
| `content/` | 결과물 고치기·사진 교체·공유·내려받기·게시 저장소 구현 |
| `account/` | 가입 동의·계정 삭제 저장소 구현 |
| `genre/` | 장르 목록 저장소 구현 |
| `page/` | 블로그 글·상세페이지 저장소 구현 |

## 규칙·테스트

- domain·application·infrastructure·api만 가져온다. 옛 features·shared를 가져오지 않는다.
- `app/providers.tsx`에서만 화면 쪽과 연결한다. 저장소 객체는 한 번 만들고 재사용한다.
- `cd web && npm test`: domain 규칙과 `http/repositories.test.ts`의 가짜 응답 시험. 외부 서비스에 접속하지 않는다.
- `cd web && npx tsc --noEmit && npm run lint`로 타입과 경계를 확인한다.
