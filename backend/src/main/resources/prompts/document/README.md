# document — 문서에서 사실 뽑기 지시문

| 파일 | 역할 |
| --- | --- |
| `facts.md` | 제품 하나에 올린 문서의 쪽 묶음에서 그 제품의 사실 후보를 뽑기: 사실 문장(`statement`)·원문 인용(`quote`)·위치(`locator`). 다른 제품의 줄은 뺀다. 단계는 `Stage.FACTS` |
| `sort.md` | 브랜드에 한꺼번에 올린 문서에서 사실을 제품별로 뽑기: `facts.md`의 세 칸에 제품 이름(`product`)을 더한다. 이미 있는 제품 이름을 받아 같은 제품이면 그 이름을 쓰게 한다. 단계는 `Stage.FACTS` |

- 조립과 답 읽기는 `catalog/adapter/out/ai/DocumentFactExtractor`. 답의 모양(JSON 스키마)도 거기에 있다. 출력 모양을 바꾸면 스키마와 테스트의 가짜 AI(`support/DemoDocumentAi`)를 함께 고친다.
- AI 답은 그대로 믿지 않는다. `catalog/domain/DocumentFacts`가 인용이 그 쪽 원문에 있는지, 문장의 숫자가 인용 안에 있는지 보고 남긴다. 지시문이 먼저 막아야 버리는 후보가 줄어든다.
- 원본(애드체크)의 지시문을 한국어로 옮겼다. 회사 고유 낱말과 사실 종류(`kind`)·대상 낱말(`subject_words`) 칸은 옮기지 않았다.
- 고치면 서버 재시작 (처음 읽을 때 캐시).
