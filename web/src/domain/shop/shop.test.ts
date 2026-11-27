import { expect, test } from "vitest";
import { canAddNotice, cleanNotices, currentShopId, defaultShopInput, needsShopChoice, noticesOf, NOTICE_MAX, savesNotices, termsOf } from "./shop";

test("지금 브랜드는 마지막에 고른 브랜드, 없거나 지워졌으면 첫 브랜드", () => {
  const shops = [{ id: "a" }, { id: "b" }];
  expect(currentShopId(shops, "b")).toBe("b");
  expect(currentShopId(shops, "지운 브랜드")).toBe("a");
  expect(currentShopId(shops, null)).toBe("a");
  expect(currentShopId([], "a")).toBeNull();
});

test("브랜드가 하나면 고르는 칸을 숨긴다", () => {
  expect(needsShopChoice([{}])).toBe(false);
  expect(needsShopChoice([{}, {}])).toBe(true);
});

test("처음 만드는 브랜드는 이름 '내 브랜드'", () => {
  expect(defaultShopInput()).toMatchObject({ name: "내 브랜드", category: "GENERAL" });
});

test("필수 고지 칸이 없거나 null이면 빈 목록으로 읽고, 서버가 칸을 아는지 따로 알려 준다", () => {
  expect(noticesOf({ name: "브랜드" })).toEqual([]);
  expect(noticesOf({ requiredNotices: null })).toEqual([]);
  expect(noticesOf(null)).toEqual([]);
  expect(noticesOf({ requiredNotices: [" 부가세 별도 ", "", 3, "부가세 별도"] })).toEqual(["부가세 별도"]);
  expect(savesNotices({ name: "브랜드" })).toBe(false);
  expect(savesNotices({ requiredNotices: [] })).toBe(true);
});

test("고지 줄은 빈 줄·같은 줄을 빼고 한도까지만", () => {
  expect(cleanNotices([" 개인차가 있을 수 있어요", "", "부가세 별도", "부가세 별도 "])).toEqual(["개인차가 있을 수 있어요", "부가세 별도"]);
  const many = Array.from({ length: NOTICE_MAX + 3 }, (_, i) => `고지 ${i}`);
  expect(cleanNotices(many)).toHaveLength(NOTICE_MAX);
  expect(canAddNotice(many.slice(0, NOTICE_MAX))).toBe(false);
  expect(canAddNotice([])).toBe(true);
});

test("쓰지 않을 표현은 쉼표·줄바꿈으로 나눈다", () => {
  expect(termsOf("최저가, 1위\n완치 ,")).toEqual(["최저가", "1위", "완치"]);
});
