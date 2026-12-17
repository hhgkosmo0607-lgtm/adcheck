# platform — 공통 인프라

기능이 아닌, 모든 기능이 같이 쓰는 바탕. 여기 코드는 기능 패키지(brand·product…)를 import하지 않는다.

| 하위 패키지 | 하는 일 |
| --- | --- |
| [`security/`](security) | Supabase 로그인 토큰(JWT) 검증, 컨트롤러에 `UserId` 넣기, CORS |
| [`common/`](common) | 사용자 분리 공통 계층(`UserScopedJdbc`), 한국어 오류 응답, jsonb |
| [`ai/`](ai) | AI 공급자 연결(HTTP·인증·예비 모델), 모델 설정표, JSON 읽기 |
| [`config/`](config) | `adcheck.*` 설정 묶음, AI 제공자·모델 설정과 Gemini 연결 설정, OpenAPI 문서 |
| [`crypto/`](crypto) | 인스타 토큰 암호화 (AES-256-GCM, 키 버전) |
| [`storage/`](storage) | 비공개 파일 저장소(로컬·Supabase), 서명 주소, 공개 파일 주소 |
| [`job/`](job) | PostgreSQL 작업 대기열, 작업 처리기 실행·재시도·복구 |
| [`health/`](health) | 상태 확인 `GET /api/public/health` (로그인 없이, DB에 닿으면 200·아니면 503) |

[image/](image)의 ImageShrink는 광고와 catalog가 함께 쓰는 사진 줄이기다.

`browser/`는 브라우저 글 읽기 공용 도구다. 업무 모듈이나 주소 검사 정책은 알지 못한다.
