# document — 문서에서 사실 뽑기 지시문

| 파일 | 역할 |
| --- | --- |
| `facts.md` | 자료 문서의 쪽 묶음에서 사실 후보를 뽑기: 사실 문장(`statement`)·원문 인용(`quote`)·위치(`locator`). 단계는 `Stage.FACTS` |

- 조립과 답 읽기는 `catalog/adapter/out/ai/DocumentFactExtractor`. 답의 모양(JSON 스키마)도 거기에 있다. 출력 모양을 바꾸면 스키마와 테스트의 가짜 AI(`support/DemoDocumentAi`)를 함께 고친다.
- AI 답은 그대로 믿지 않는다. `catalog/domain/DocumentFacts`가 인용이 그 쪽 원문에 있는지, 문장의 숫자가 인용 안에 있는지 보고 남긴다. 지시문이 먼저 막아야 버리는 후보가 줄어든다.
- 원본(애드체크)의 지시문을 한국어로 옮겼다. 회사 고유 낱말과 사실 종류(`kind`)·대상 낱말(`subject_words`) 칸은 옮기지 않았다.
- 고치면 서버 재시작 (처음 읽을 때 캐시).
