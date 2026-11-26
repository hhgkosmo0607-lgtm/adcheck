import { expect, test, vi } from "vitest";
import type { ReactElement } from "react";
import type { PageView } from "@/domain/page/types";

vi.mock("@/ui/shared", () => ({ Button: "button", Card: "card", Chip: "chip", cx: (...parts: unknown[]) => parts.filter(Boolean).join(" ") }));
import { PageReport } from "./page-report";

type Element = ReactElement<Record<string, unknown>>;
function elements(node: unknown): Element[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const e = node as Element;
  return [e, ...elements(e.props.children)];
}
const text = (e: Element) => [e.props.children].flat().filter(c => typeof c === "string").join("");
const page: PageView = {
  id: "p1", productId: "prod", kind: "BLOG", status: "DONE", title: "제목",
  sections: [{ kind: "INTRO", blocks: [{ type: "TEXT", text: "용량은 350ml예요." }, { type: "TEXT", text: "감기를 낫게 해요." }] }],
  report: { passed: false, findings: [
    { rule: "NUMBER", severity: "FAIL", sectionIndex: 0, blockIndex: 0, found: "350ml", suggest: "500ml", message: "자료에는 500ml예요" },
    { rule: "MEDICAL", severity: "FAIL", sectionIndex: 0, blockIndex: 1, found: "낫게", suggest: null, message: "치료 표현이에요" },
    { rule: "MEANING", severity: "CHECK", sectionIndex: 0, blockIndex: 9, found: "없는 문장", message: "뜻이 달라요" },
  ] },
};

test("규칙을 쉬운 말로, 심각도를 고쳐야 함·확인 권장으로 보여 준다", () => {
  const all = elements(PageReport({ page, busy: false, onShow: vi.fn(), onFix: vi.fn() }));
  const texts = all.map(text);
  expect(texts).toEqual(expect.arrayContaining(["실패", "검수에서 실패한 항목이 있어요", "자료와 다른 숫자", "질병·치료처럼 읽히는 표현", "고쳐야 함", "확인 권장"]));
  expect(texts.join(" ")).not.toMatch(/NUMBER|MEDICAL|MEANING/);
});

test("본문에서 보기는 그 블록으로, 고치기는 바꿀 값이 있는 항목에만 있고 누르면 그 항목을 넘긴다", () => {
  const onShow = vi.fn(), onFix = vi.fn();
  const buttons = elements(PageReport({ page, busy: false, onShow, onFix })).filter(e => e.type === "button");
  expect(buttons.map(text)).toEqual(["본문에서 보기", "‘500ml’(으)로 고치기", "본문에서 보기"]);
  (buttons[0].props.onClick as () => void)();
  expect(onShow).toHaveBeenCalledWith("page-block-0-0");
  (buttons[1].props.onClick as () => void)();
  expect(onFix).toHaveBeenCalledWith(page.report!.findings![0]);
  (buttons[2].props.onClick as () => void)();
  expect(onShow).toHaveBeenLastCalledWith("page-block-0-1");
});

test("고치는 중에는 고치기 단추를 막고, 통과하면 통과로 보인다", () => {
  const busy = elements(PageReport({ page, busy: true, onShow: vi.fn(), onFix: vi.fn() })).filter(e => e.type === "button");
  expect(busy[1].props.disabled).toBe(true);
  const passed = elements(PageReport({ page: { ...page, report: { passed: true, findings: [] } }, busy: false, onShow: vi.fn(), onFix: vi.fn() }));
  expect(passed.map(text)).toEqual(expect.arrayContaining(["통과", "검수를 통과했어요"]));
  expect(passed.filter(e => e.type === "button")).toHaveLength(0);
});
