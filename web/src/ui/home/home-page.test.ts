import { expect, test, vi } from "vitest";
import type { ReactElement } from "react";

const mocks = vi.hoisted(() => ({ remove: vi.fn(), reload: vi.fn(), replace: vi.fn(), refresh: vi.fn() }));
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({ request: { remove: mocks.remove }, brand: {} }) }));
vi.mock("next/navigation", () => ({ useRouter: () => mocks }));
vi.mock("@/application/shared/use-load", () => ({ useLoad: () => ({
  data: { brands: [{ id: "b", name: "브랜드" }], requests: [{ id: "r", status: "DONE", productName: "광고" }] },
  reload: mocks.reload,
}) }));
vi.mock("@/ui/shared/delete-button", () => ({ DeleteButton: "delete", adDeleteMessage: "인스타 게시물은 남아요" }));
import HomePage from "./home-page";

function elements(node: unknown): ReactElement<Record<string, unknown>>[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const e = node as ReactElement<Record<string, unknown>>;
  return [e, ...elements(e.props.children)];
}
test("목록의 삭제 버튼은 고른 요청을 지우고 목록을 다시 읽는다", async () => {
  const button = elements(HomePage()).find(e => e.type === "delete")!;
  await (button.props.onDelete as () => Promise<void>)();
  expect(mocks.remove).toHaveBeenCalledWith({ id: "r" });
  (button.props.onDeleted as () => void)();
  expect(mocks.reload).toHaveBeenCalledTimes(1);
});
