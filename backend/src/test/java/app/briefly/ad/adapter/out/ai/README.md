# ai

`PromptAssemblerTest`는 예시가 없는 기존 호출 골든 파일과 예시가 있는 기획·문안·디자인 지시를 함께 확인한다.

후기·혜택 자료가 기획·문안·다시 쓰기·수정·검수까지 전달되고 브리프 JSON에 보존되는지도 확인한다. 실제 AI 호출은 없다.

`CreativeChoiceTextTest.java`: 도메인에서 옮긴 예시 선택 지시문의 사진/설명 우선·사진 영역·조건 보존.

`PromptV2Test.java`: [시험용] 자료의 6방향 × 4단계 조립 결과를 prompts-golden-v2와 비교. PromptAssemblerTest는 v1을 명시해 기존 고정 파일을 유지.

`AdMaterialTextTest.java`: 모든 카드 구성의 기획·카피에 참고 재료 칸과 사실 번호 금지 안내가 들어가는지, 빈 재료는 입력을 바꾸지 않는지 검사한다.
