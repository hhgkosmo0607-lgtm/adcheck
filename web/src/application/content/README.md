# application/content — 결과물 고치기·사진 교체·공유·내려받기·게시 포트

`ports.ts`에 화면이 쓰는 `ContentRepository` 인터페이스를 둔다. API 주소·HTTP 메서드·구현은 모른다.

- 생성 API 규격은 `import type`으로만 사용한다 (CA-6 예외).
- 화면은 `useRepositories().content`로 사용한다. 구현은 `app/providers.tsx`에서 넣는다.
- 확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.

## 화면 동작

| 파일 | 하는 일 |
| --- | --- |
| `use-copy-editor.ts` | 문장 입력 상태·저장 흐름·422 규칙 위반과 경고 확인·카드 다시 쓰기. 변경·길이 검사·저장 차이는 `domain/shared/copy-draft.ts`에 맡김 |
| `use-preview.ts` | 미리보기 상태·이전 버전 읽기·되돌리기·입력칸 밖 ⌘Z/Ctrl+Z |
| `use-publish.ts` | 게시 요청·게시 기록·대기 중 3초/예약 대기 60초 폴링과 종료 |

`use-preview.ts`의 되돌리기 단축키 구독은 browser 포트를 쓴다.
