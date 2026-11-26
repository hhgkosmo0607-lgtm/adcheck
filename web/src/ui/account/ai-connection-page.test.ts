import { beforeEach, expect, test, vi } from "vitest";
import type { ReactElement } from "react";

const hooks = vi.hoisted(() => {
  let values: unknown[] = [], cursor = 0;
  return {
    reset() { values = []; cursor = 0; }, render() { cursor = 0; },
    useRef<T>(value: T) { const i = cursor++; return values[i] ??= { current: value }; },
    useState<T>(value: T) { const i = cursor++; if (!(i in values)) values[i] = value; return [values[i], (v: T) => { values[i] = v; }]; },
    Suspense: "suspense",
  };
});
const fake = vi.hoisted(() => ({
  account: { aiConnections: vi.fn(), connectAi: vi.fn(), disconnectAi: vi.fn() },
  browser: { navigate: vi.fn() }, confirm: vi.fn(), reload: vi.fn(),
  data: [] as { provider: string; status: string; keyLast4: string }[], params: new URLSearchParams(),
}));
vi.mock("react", () => hooks);
vi.mock("next/navigation", () => ({ useSearchParams: () => fake.params }));
vi.mock("@/application/repositories", () => ({ useRepositories: () => fake }));
vi.mock("@/application/shared/use-load", () => ({ useLoad: () => ({ data: fake.data, loading: false, error: null, reload: fake.reload }) }));
vi.mock("@/ui/shared", () => ({ Button: "button", Card: "card", ErrorText: "error", Spinner: "spinner" }));
vi.mock("@/ui/shared/confirm", () => ({ useConfirm: () => fake.confirm }));
import { AiConnectionPanel } from "./ai-connection-page";

function elements(node: unknown): ReactElement<Record<string, unknown>>[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const e = node as ReactElement<Record<string, unknown>>;
  return [e, ...elements(e.props.children)];
}
function render() { hooks.render(); return elements(AiConnectionPanel()); }
function click(label: string) {
  const button = render().find(e => e.type === "button" && e.props.children === label);
  expect(button).toBeDefined();
  return (button!.props.onClick as () => Promise<void>)();
}
beforeEach(() => {
  hooks.reset(); vi.resetAllMocks(); fake.data = []; fake.params = new URLSearchParams();
  fake.account.connectAi.mockResolvedValue({ url: "https://example.invalid/auth" });
});

test("연결하지 않은 상태에서 서버가 준 연결 주소를 연다", async () => {
  expect(render().some(e => e.props.children === "연결하지 않음")).toBe(true);
  await click("OpenRouter 연결");
  expect(fake.account.connectAi).toHaveBeenCalledOnce();
  expect(fake.browser.navigate).toHaveBeenCalledWith("https://example.invalid/auth");
});

test.each(["CONNECTED", "NEEDS_ATTENTION"])("연결 상태 %s와 끝 네 자리, 다시 연결을 보여 준다", status => {
  fake.data = [{ provider: "OPENROUTER", status, keyLast4: "abcd" }];
  const tree = render();
  expect(tree.some(e => typeof e.props.children === "string" && e.props.children.includes("…abcd"))).toBe(true);
  expect(tree.some(e => e.props.children === "다시 연결")).toBe(true);
  if (status === "NEEDS_ATTENTION") expect(tree.some(e => typeof e.props.children === "string" && e.props.children.includes("지금은 Briefly 기본 AI"))).toBe(true);
});

test("끊기 확인을 취소하면 유지하고 승인하면 끊은 뒤 새로 읽는다", async () => {
  fake.data = [{ provider: "OPENROUTER", status: "CONNECTED", keyLast4: "abcd" }];
  fake.confirm.mockResolvedValueOnce(false).mockResolvedValueOnce(true);
  await click("연결 끊기");
  expect(fake.confirm).toHaveBeenCalledWith(expect.objectContaining({ title: "OpenRouter 연결을 끊을까요?", confirmLabel: "연결 끊기" }));
  expect(fake.account.disconnectAi).not.toHaveBeenCalled();
  await click("연결 끊기");
  expect(fake.account.disconnectAi).toHaveBeenCalledOnce();
  expect(fake.reload).toHaveBeenCalledOnce();
});

test.each([["ok", "OpenRouter 계정을 연결했어요."], ["cancelled", "연결을 취소했어요."], ["error", "연결 실패 안내"]])("콜백 %s 결과를 알린다", (result, text) => {
  fake.params = new URLSearchParams({ result, message: "연결 실패 안내" });
  expect(render().find(e => e.props.role === "status")?.props.children).toBe(text);
});

test("연결 시작 오류를 보여 주고 중복 요청을 막는다", async () => {
  let reject!: (error: Error) => void;
  fake.account.connectAi.mockReturnValue(new Promise((_, no) => { reject = no; }));
  const pending = click("OpenRouter 연결");
  await click("OpenRouter 연결");
  expect(fake.account.connectAi).toHaveBeenCalledOnce();
  const error = new Error("연결 주소 오류"); reject(error); await pending;
  expect(render().find(e => e.type === "error")?.props.error).toBe(error);
  expect(fake.browser.navigate).not.toHaveBeenCalled();
});
