import { beforeEach, expect, test, vi } from "vitest";
import type { ReactElement } from "react";

const hooks = vi.hoisted(() => {
  let values: unknown[] = [], cursor = 0;
  return {
    reset() { values = []; cursor = 0; },
    render() { cursor = 0; },
    useRef<T>(value: T) { const i = cursor++; return values[i] ??= { current: value }; },
    useState<T>(value: T) {
      const i = cursor++;
      if (!(i in values)) values[i] = value;
      return [values[i], (next: T) => { values[i] = next; }];
    },
  };
});
const confirm = vi.hoisted(() => vi.fn());
vi.mock("react", () => hooks);
vi.mock("./confirm", () => ({ useConfirm: () => confirm }));
vi.mock("@/ui/shared", () => ({ Button: "button", ErrorText: "error" }));
import { DeleteButton, adDeleteMessage, brandDeleteMessage } from "./delete-button";

function elements(node: unknown): ReactElement<Record<string, unknown>>[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const e = node as ReactElement<Record<string, unknown>>;
  return [e, ...elements(e.props.children)];
}
const remove = vi.fn(), reload = vi.fn();
function render(message = adDeleteMessage) {
  hooks.render();
  const tree = DeleteButton({ label: "광고 삭제", message, onDelete: remove, onDeleted: reload });
  const all = elements(tree);
  return { click: all.find(e => e.type === "button")!.props.onClick as () => Promise<void>, all };
}
beforeEach(() => { hooks.reset(); vi.resetAllMocks(); remove.mockResolvedValue(undefined); });

test.each([adDeleteMessage, brandDeleteMessage])("삭제 범위와 인스타 게시물 유지 안내를 확인받고 취소하면 그대로 둔다", async message => {
  confirm.mockResolvedValue(false);
  await render(message).click();
  expect(confirm).toHaveBeenCalledWith(expect.objectContaining({ message, danger: true, confirmLabel: "삭제" }));
  expect(message).toContain("인스타 게시물은 남아요");
  expect(message).toContain("되돌릴 수 없어요");
  expect(remove).not.toHaveBeenCalled();
  expect(reload).not.toHaveBeenCalled();
});

test("삭제가 끝난 뒤에만 목록을 갱신하고 중복 클릭을 막는다", async () => {
  let done!: () => void;
  remove.mockReturnValue(new Promise<void>(resolve => { done = resolve; }));
  confirm.mockResolvedValue(true);
  const first = render().click();
  await Promise.resolve();
  await render().click();
  expect(remove).toHaveBeenCalledTimes(1);
  expect(reload).not.toHaveBeenCalled();
  done();
  await first;
  expect(reload).toHaveBeenCalledTimes(1);
});

test("409 오류를 보여 주고 목록은 그대로 두며 다시 시도할 수 있다", async () => {
  confirm.mockResolvedValue(true);
  const error = new Error("만들거나 게시하는 중에는 지울 수 없어요");
  remove.mockRejectedValueOnce(error);
  await render().click();
  expect(render().all.find(e => e.type === "error")?.props.error).toBe(error);
  expect(reload).not.toHaveBeenCalled();
  await render().click();
  expect(reload).toHaveBeenCalledTimes(1);
});
