import { describe, expect, it } from "vitest";
import { collapse } from "./collapse";

const list = ["a", "b", "c", "d", "e", "f"];

describe("collapse", () => {
  it("한도 안이면 다 보이고 숨긴 것이 없다", () => {
    expect(collapse(["a", "b"], 3, false, () => false)).toEqual({ shown: ["a", "b"], hidden: 0 });
  });
  it("접으면 앞에서 한도만큼, 숨긴 개수를 센다", () => {
    expect(collapse(list, 3, false, () => false)).toEqual({ shown: ["a", "b", "c"], hidden: 3 });
  });
  it("고른 것은 뒤에 있어도 보인다", () => {
    expect(collapse(list, 3, false, x => x === "f")).toEqual({ shown: ["a", "b", "c", "f"], hidden: 2 });
  });
  it("펼치면 다 보인다", () => {
    expect(collapse(list, 3, true, () => false)).toEqual({ shown: list, hidden: 0 });
  });
});
