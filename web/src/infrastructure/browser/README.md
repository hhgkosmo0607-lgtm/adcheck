# infrastructure/browser — 브라우저 사진 색 읽기

`palette.ts`는 application/shared/photo-colors.ts의 PhotoColors 포트를 구현한다. Image·canvas로 사진 픽셀을 읽고 domain/shared/palette의 계산을 쓴다. app/providers.tsx가 연결한다.

loadImage·extractPalette·autoCardColor·colorAt의 기존 동작을 유지한다. 화면은 이 구현을 직접 가져오지 않는다.
확인: `cd web && npx tsc --noEmit && npm run lint && npm test`.

`browser.ts`: `BrowserFeatures` 구현. 마지막 브랜드 저장, 공유 지원 확인·캡션 복사·파일 공유, 이동·기본 확인창·키 입력 구독. 공유는 복사 완료를 기다리지 않고 같은 누름 안에서 연다. `browser.test.ts`: 저장 차단·복사와 공유 순서·복사 실패·공유 취소와 실패 시험.

`browser.ts`의 `copyText`·`copyRich`: 서버에서 받아 올 글은 약속째 `ClipboardItem`에 넘겨 누른 순간에 복사를 시작한다(사파리). 서버가 거절하면 그 오류를 그대로 던진다. `saveText`는 글을 파일로, `saveUrl`은 주소의 파일을 내려받고 읽지 못하면 새 창으로 연다.
