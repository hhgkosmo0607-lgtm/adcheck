import { expect, it, vi } from "vitest";
import { readFact } from "@/domain/product/facts";
import { useFactStore } from "./use-fact-store";

const confirmFact = vi.hoisted(() => vi.fn());
vi.mock("../repositories", () => ({ useRepositories: () => ({ product: { confirmFact } }) }));
vi.mock("react", () => ({ useState: (initial: unknown) => [initial, vi.fn()] }));

it("둘 다 확정을 고른 경우에만 대기 사실에 keepBoth를 보내고 목록을 새로 읽는다", async () => {
  const onChanged = vi.fn();
  const store = useFactStore("product", onChanged);
  const clash = { pending: readFact({ id: "new", status: "PENDING" }), current: readFact({ id: "old" }) };
  await expect(store.confirm("other")).resolves.toBe(true);
  await expect(store.keepBoth(clash)).resolves.toBe(true);
  expect(confirmFact.mock.calls).toEqual([[{ factId: "other" }], [{ factId: "new", keepBoth: true }]]);
  expect(onChanged).toHaveBeenCalledTimes(2);
});
