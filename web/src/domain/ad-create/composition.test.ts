import { describe, expect, it } from "vitest";
import { DEFAULT_CARDS, photoOnlyCards, recommendedCards } from "./composition";

describe("카드 장수 규칙", () => {
  it("서버처럼 사실 수에 두 장을 더하고 최소·기본 장수로 맞춘다", () => {
    expect(DEFAULT_CARDS).toBe(8);
    for (const [minimum, expected] of [[3, [3, 3, 5, 8]], [4, [4, 4, 5, 8]]] as const) {
      [0, 1, 3, 10].forEach((facts, i) => expect(recommendedCards(minimum, facts)).toBe(expected[i]));
    }
    expect(recommendedCards(9, 10)).toBe(9);
  });
  it("사진만은 두 장부터 허용하고 열 장에서 자른다", () => {
    expect([0, 1, 2, 10, 12].map(photoOnlyCards)).toEqual([null, null, 2, 10, 10]);
  });
});
