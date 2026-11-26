# examples — 광고 예시

| 폴더 | 역할 |
| --- | --- |
| `goods/ · fashion/ · beauty/ · app/` | 가상 브랜드의 완성 광고 카드 1~3.jpg. 장르 예시와 홈 광고 띠에서 사용한다. |
| [photos/](photos/README.md) | 구성·배치 예시와 완성 광고에 쓰는 무료 실물 사진 12장. 출처와 라이선스는 폴더 README에 있다. |

문구는 `web/src/domain/ad-create/ad-example-data.ts`와 `creative-example-data.ts`의 고정값이다. 제목은 사실, 본문은 생활에서 쓰는 순간을 담고, 한 광고의 본문은 해요체로 맞춘다. 브랜드·제품명은 구매 안내 본문에 되풀이하지 않는다. 예시·가상 브랜드 표시를 유지한다. 사진 속 제품의 실제 사양이나 서비스 기능을 뜻하지 않는다.

완성 광고를 다시 만들려면 저장소 루트에서 실행한다.

```bash
cd backend && ./gradlew test --offline -Pexamples --tests '*ExamplesRefreshTest' --rerun-tasks
```

`ExamplesRefreshTest`는 현재 `CardRenderer`에 로컬 무료 사진·고정 문구·고정 배치 시드를 넣는다. 생활용품·화장품은 혼합형, 패션은 룩북형, 앱은 서비스 소개형으로 그린다. 장르 예시 12장과 홈 전용 쇼케이스 15장을 모두 그리는 데 성공한 뒤 덮어쓴다. 앱 사진은 사용 환경 사진이므로 화면 캡처용 기기 틀을 쓰지 않는다. 실제 AI·외부 서비스·새 사진 내려받기는 쓰지 않는다. Chromium이 설치된 환경에서 실행해야 한다.

기본 테스트는 문구 품질만 검사한다. 그림을 덮어쓰는 테스트는 `-Pexamples`로 고를 때만 실행한다.
