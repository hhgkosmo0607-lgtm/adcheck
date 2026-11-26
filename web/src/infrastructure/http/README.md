# infrastructure/http — 공통 HTTP 처리

| 파일 | 역할 |
| --- | --- |
| `photo-upload.ts` | 도메인 크기 계산으로 캔버스 축소. JPEG 품질 0.9·PNG 투명도 보존, 축소 뒤 15MB 검사. 브라우저가 못 읽는 형식은 그대로 보내 서버가 안내한다. `api.ts`의 제품·주제·로고 업로드에 공통 적용 |
| `photo-upload.test.ts` | 형식별 축소·투명도·원본 유지·못 읽는 형식 그대로·축소 전후 용량 초과·임시 URL 해제 검사 |
| `api.ts` | openapi-fetch·unwrap, 인증 헤더, 401 갱신, multipart 올리기(사진 `uploadFile`, 문서 그대로 `uploadRaw`)·파일 내려받기 |
| `http.ts` | fetch 실패를 한국어 `OfflineError`로 바꾸기 |
| `repositories.test.ts` | 가짜 세션·fetch로 401 재시도/만료, 204, 422 본문·경고 확인 저장, multipart 3종, 공유 이미지·내려받기·접속 오류 확인 |

- 401 자동 재전송은 기존처럼 GET·HEAD·DELETE에만 한다. 본문 있는 요청은 갱신 뒤 다시 누르도록 안내한다.
- 공유 이미지 미리 받기와 인스타 204 처리는 해당 저장소가 맡는다.
- 확인: `cd web && npm test`. 실제 외부 서비스·AI를 호출하지 않는다.


`repositories.test.ts`는 판매 페이지 후기 후보 API의 POST 주소와 quote·sourceUrl 배열 계약도 확인한다.

`repositories.test.ts`는 상세 정보 저장 API(PUT /api/products/{id}/specs)의 주소·본문도 확인한다.

`repositories.test.ts`: 상세 후보 POST 경로·후보/빈 응답 계약·조회 시 저장 요청 없음, 사진 순서 PUT(`/api/products/{id}/photos/order`, 사진 ID 전부)도 확인한다.

`repositories.test.ts`는 AI 계정 연결 조회·연결 시작(`returnTo=WEB`)·해제가 로그인 헤더와 정해진 API를 쓰는지도 확인한다.
