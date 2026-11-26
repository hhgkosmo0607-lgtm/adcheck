# paint — 카드 만들기

`CardMaker.java`: 틀이 AI 디자인을 허용하면(혼합형·사진만 제외) 분위기와 상관없이 DesignerAi 디자인 → CardPainter 그리기·검사 → 걸린 카드만 한 번 고치기 → 그래도 안 되면 분위기 기본 틀로 그리기다. 분위기는 디자인 지시의 참고로만 넘어간다. 이전 디자인은 새로 요청하지 않고 쓴다.

설정은 생성자의 boolean으로 받는다. 스프링·JSON·Playwright를 직접 쓰지 않는다. 진행 단계 DESIGN·RENDER, 사용량과 이전 디자인 보존은 그대로다.

CardMakerTest로 통과·부분 수정·기본 틀·재사용·진행 단계를 확인한다.

`CardMaker`는 예시를 선택했는데 배정된 사진이 하나도 없으면 실패를 반환한다. 선택을 무시한 글 카드만으로 성공 처리하지 않는다.

코드의 클래스 참조는 import를 쓴다. `ObjectDesignTest`가 전체 경로 참조를 막는다.

`CardMaker.java`는 틀의 `aiDesign` 정책이 꺼져 있으면 기존 디자인이 있어도 기본 틀로 그린다. `CardMakerTest.photoOnlyNeverDesignsEvenWhenAiDesignIsEnabled`가 AI 디자인을 켜도 호출하지 않는지 확인한다.
