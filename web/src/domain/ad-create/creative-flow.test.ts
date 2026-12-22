import { describe, expect, it } from "vitest";
import { CREATIVE_FLOW } from "./creative-flow";
import { CREATIVE_EXAMPLES } from "./creative-choice";
import { targetSuggestions } from "./target-suggestions";

describe("예시별 카드 흐름 한 줄", () => {
  it("모든 예시에 표지로 시작해 구매로 끝나는 흐름이 있다", () => {
    for (const example of CREATIVE_EXAMPLES) {
      const flow = CREATIVE_FLOW[example.id];
      expect(flow.startsWith("표지")).toBe(true);
      expect(flow.endsWith("구매")).toBe(true);
    }
  });

  it("비교·후기·혜택은 그 방향의 필수 카드가 흐름에 보인다", () => {
    expect(CREATIVE_FLOW.COMPARISON).toContain("비교 기준");
    expect(CREATIVE_FLOW.REVIEW).toContain("후기 인용");
    expect(CREATIVE_FLOW.OFFER).toContain("혜택 조건");
  });
});

describe("타깃 빠른 선택", () => {
  it("사용 가능한 장르마다 제안이 있고, 장르가 없으면 제안하지 않는다", () => {
    for (const genre of ["FASHION", "GOODS", "BEAUTY", "FOOD", "APP"] as const) {
      expect(targetSuggestions(genre).length).toBeGreaterThanOrEqual(4);
    }
    expect(targetSuggestions(null)).toEqual([]);
  });
});
