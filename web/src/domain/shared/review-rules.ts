// 검수 규칙 이름을 쉬운 말로. 블로그·상세 검수표와 받은 글 검수가 같이 쓴다.
// RETIRED_VALUE·MISSING_NOTICE는 docs/store-flow.md 2·4장의 이름. 광고 표시 규칙의 이름은 문서에 없어 후보를 함께 둔다.

const RULE: Record<string, string> = {
  NUMBER: "자료와 다른 숫자",
  RETIRED_VALUE: "지금은 쓰지 않는 이전 값",
  UNKNOWN_FACT: "없는 근거 번호",
  LEFTOVER: "지우지 않은 작업 메모",
  SUPERLATIVE: "근거 없는 최고·비교 표현",
  MEDICAL: "질병·치료처럼 읽히는 표현",
  FORBIDDEN: "브랜드에서 쓰지 않기로 한 표현",
  EMPTY: "비어 있는 곳",
  MEANING: "자료와 뜻이 다른 문장",
  MISSING_NOTICE: "빠진 필수 고지",
  MISSING_DISCLOSURE: "광고·협찬 표시 없음",
  AD_DISCLOSURE: "광고·협찬 표시 없음",
  DISCLOSURE: "광고·협찬 표시 없음",
};

/** 규칙 이름을 쉬운 말로. 모르는 규칙은 "확인이 필요한 곳" */
export function ruleLabel(rule: string): string {
  return RULE[rule] ?? "확인이 필요한 곳";
}
