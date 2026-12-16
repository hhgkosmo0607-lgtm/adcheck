import { beforeEach, expect, test, vi } from "vitest";
import type { ReactElement } from "react";
import type { PageView } from "@/domain/page/types";

// DOM 없이 화면 요소 트리만 본다. 고치기 동작(usePageEditor)은 가짜다.
vi.mock("react", () => ({ useState: <T,>(value: T) => [value, () => {}] }));
const editor = vi.hoisted(() => ({ busy: null as string | null, error: null, refresh: vi.fn(), applyFix: vi.fn(), recheck: vi.fn() }));
vi.mock("@/application/page/use-page-editor", () => ({ usePageEditor: () => editor }));
vi.mock("@/ui/shared", () => ({ Button: "button", Card: "card", Chip: "chip", ErrorText: "error" }));
vi.mock("./page-body", () => ({ PageBody: "body" }));
vi.mock("./page-export", () => ({ PageExport: "export" }));
vi.mock("./page-report", () => ({ PageReport: "report" }));
import { PageResult } from "./page-result";

type Element = ReactElement<Record<string, unknown>>;
function elements(node: unknown): Element[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const e = node as Element;
  return [e, ...elements(e.props.children)];
}
const recheckButton = (page: PageView) =>
  elements(PageResult({ page, onChanged: () => {} })).find(e => e.type === "button" && e.props.children === "다시 검수");
const page: PageView = {
  id: "p1", productId: "prod", kind: "DETAIL", status: "DONE", title: "크림",
  sections: [{ kind: "INGREDIENT_LIST", blocks: [{ type: "TEXT", text: "정제수, 향료" }] }],
  report: { passed: false, findings: [{ rule: "FORBIDDEN", severity: "FAIL", sectionIndex: 0, blockIndex: 0, found: "향료" }] },
};
beforeEach(() => { vi.resetAllMocks(); editor.busy = null; editor.recheck.mockResolvedValue(true); });

test("검수에 실패한 글은 다시 검수 단추를 보이고, 누르면 지금 사실로 다시 검수한다", () => {
  const button = recheckButton(page)!;
  expect(button).toBeDefined();
  (button.props.onClick as () => void)();
  expect(editor.recheck).toHaveBeenCalledOnce();
});

test("통과한 글은 다시 검수 단추가 없고, 다른 일을 하는 중에는 막는다", () => {
  expect(recheckButton({ ...page, report: { passed: true, findings: [] } })).toBeUndefined();
  editor.busy = "0:0";
  expect(recheckButton(page)!.props.disabled).toBe(true);
});
