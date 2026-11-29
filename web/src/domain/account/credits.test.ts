import { describe, expect, it } from "vitest";
import { creditsProblem, creditsView, outOfCredits, outOfCreditsMessage, planLabel } from "./credits";

const free = { plan: "FREE", month: "2026-11", allowance: 5, extra: 0, used: 3, remaining: 2 };

describe("제작 크레딧", () => {
  it("남은 횟수와 요금제를 쉬운 말로 보인다", () => {
    expect(creditsView(free)).toEqual({ title: "이번 달 남은 횟수 2번", detail: "무료 · 5번 중 3번 씀", empty: false, ratio: 0.4 });
    expect(planLabel({ ...free, plan: "PAID" })).toBe("유료");
  });

  it("운영자가 더 준 횟수도 합쳐 센다", () => {
    expect(creditsView({ ...free, extra: 5, used: 5, remaining: 5 }).detail).toBe("무료 · 10번 중 5번 씀");
  });

  it("다 쓰면 서버와 같은 말로 막는다", () => {
    const empty = { ...free, used: 5, remaining: 0 };
    expect(outOfCredits(empty)).toBe(true);
    expect(creditsView(empty).empty).toBe(true);
    expect(creditsProblem(empty, 1)).toBe(outOfCreditsMessage(empty));
    expect(outOfCreditsMessage(empty)).toBe("이번 달 만들 수 있는 횟수(5번)를 모두 썼어요. 다음 달 1일에 다시 채워져요");
  });

  it("남은 횟수보다 많이 고르면 줄이라고 한다", () => {
    expect(creditsProblem(free, 3)).toBe("이번 달 남은 횟수가 2번이에요. 결과물을 2개까지 골라 주세요");
    expect(creditsProblem(free, 2)).toBeNull();
  });

  it("크레딧을 못 읽었으면 막지 않는다", () => {
    expect(creditsProblem(null, 3)).toBeNull();
    expect(creditsProblem(free, 0)).toBeNull();
  });
});
