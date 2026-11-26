# .github — 자동 테스트 (CI)

develop·main에 올리거나 PR을 열면 GitHub Actions가 검사를 돌린다. 결과는 저장소의 **Actions** 탭과 커밋 옆 ✓/✗ 표시로 본다.

| 파일 | 하는 일 |
| --- | --- |
| `dependabot.yml` | 버전 올리기 알림: 백엔드(gradle)·웹(npm)·앱(pub)·Actions를 주 1회 확인해 올리기 요청(PR)을 연다. 종류마다 5개까지 |
| `workflows/test.yml` | 백엔드(`./gradlew test`, JDK 25)·웹(`tsc`·`lint`·`npm test`, Node 24)·앱(`flutter analyze`·`flutter test`, Flutter 3.47.7)을 따로 돌린다. 백엔드가 실패하면 테스트 보고서를 내려받을 수 있게 남긴다 |

## 규칙

- 비밀값(키·토큰)을 쓰지 않는다. 테스트는 내장 DB·가짜 AI로 돈다. 렌더링(`-Prender`, 크로미움)·실제 AI(`-Plive`)·API 규격 내보내기는 기본 테스트에서 빠져 있어 CI에서도 돌지 않는다 → 그림이 바뀌는 작업은 로컬에서 `-Prender`로 확인
- 버전(JDK·Node·Flutter)을 올리면 이 파일도 같이 고친다
- 웹은 타입 검사 전에 `npx next typegen`으로 Next.js 화면 타입(`LayoutProps` 등)을 만든다. GitHub 검사에서도 이 타입이 있어야 첫 실행부터 통과한다.
- 같은 갈래에 새로 올리면 앞의 검사는 취소하고 새 것만 돈다
