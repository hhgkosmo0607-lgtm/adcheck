import { expect, test } from "vitest";
import { HOME_STEPS, nextStep, recentFirst, stepState } from "./next-step";

const product = { id: "p1", name: "텀블러", confirmed: 0, pending: 0 };

test("제품 없음 → 제품 추가, 확정 사실 없음 → 사실 넣기, 확정 대기 → 확인하기, 준비됨 → 만들기", () => {
  expect(nextStep([])).toMatchObject({ step: "product", href: "/store" });
  expect(nextStep([product])).toMatchObject({ step: "facts", href: "/products/p1?tab=facts" });
  expect(nextStep([{ ...product, confirmed: 3 }, { id: "p2", name: "컵", confirmed: 1, pending: 2 }])).toMatchObject({ step: "pending", href: "/products/p2?tab=facts", title: "확정을 기다리는 사실이 2개 있어요" });
  expect(nextStep([product, { ...product, id: "p2", confirmed: 2 }])).toMatchObject({ step: "make", href: "/make" });
});

test("확정 사실이 없어도 확정 대기가 있으면 그것부터 확인한다", () => {
  expect(nextStep([{ ...product, pending: 4 }]).step).toBe("pending");
});

test("단계 상태: 앞은 끝남, 지금 할 일 하나, 뒤는 아직", () => {
  expect(HOME_STEPS.map(s => stepState(s.step, "facts"))).toEqual(["done", "now", "later", "later"]);
  expect(HOME_STEPS.map(s => stepState(s.step, "make"))).toEqual(["done", "done", "done", "now"]);
});

test("최근 것부터 자르고, 만든 때가 없거나 잘못된 것은 뒤로 보낸다. 원래 목록은 그대로", () => {
  const items = [{ id: "a", createdAt: "2026-01-01T00:00:00Z" }, { id: "b", createdAt: null }, { id: "c", createdAt: "2026-03-01T00:00:00Z" }, { id: "d", createdAt: "잘못" }];
  expect(recentFirst(items, 2).map(i => i.id)).toEqual(["c", "a"]);
  expect(recentFirst(items, 9).map(i => i.id).slice(0, 2)).toEqual(["c", "a"]);
  expect(items.map(i => i.id)).toEqual(["a", "b", "c", "d"]);
});
