import { describe, expect, it } from "vitest";
import { isCover, movePhoto, sameOrder } from "./photo-order";

describe("제품 사진 순서", () => {
  const ids = ["a", "b", "c", "d"];
  it("끌어 놓은 자리로 옮긴다 (앞으로·뒤로)", () => {
    expect(movePhoto(ids, 2, 0)).toEqual(["c", "a", "b", "d"]);
    expect(movePhoto(ids, 0, 3)).toEqual(["b", "c", "d", "a"]);
    expect(movePhoto(ids, 1, 2)).toEqual(["a", "c", "b", "d"]);
  });
  it("← → 버튼처럼 한 칸씩 옮긴다. 끝에서는 그대로", () => {
    expect(movePhoto(ids, 1, 0)).toEqual(["b", "a", "c", "d"]);
    expect(movePhoto(ids, 3, 4)).toEqual(ids);
    expect(movePhoto(ids, 0, -1)).toEqual(ids);
  });
  it("원래 목록은 바꾸지 않는다", () => {
    const before = [...ids];
    movePhoto(ids, 0, 2);
    expect(ids).toEqual(before);
  });
  it("맨 앞 사진이 대표", () => {
    expect(isCover(0)).toBe(true);
    expect(isCover(1)).toBe(false);
    expect(movePhoto(ids, 3, 0)[0]).toBe("d");
  });
  it("순서가 같으면 저장하지 않는다", () => {
    expect(sameOrder(ids, [...ids])).toBe(true);
    expect(sameOrder(ids, movePhoto(ids, 0, 1))).toBe(false);
  });
});
