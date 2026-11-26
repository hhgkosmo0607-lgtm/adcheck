import { afterEach, beforeEach, expect, test, vi } from "vitest";
import type { ReactElement } from "react";
import type { PageView } from "@/domain/page/types";

// DOM 없이 훅의 상태·효과 정리 순서를 실행한다 (request-page.test.ts와 같은 방식).
const hooks = vi.hoisted(() => {
  let slots: unknown[] = [];
  let cursor = 0;
  let pending: (() => void)[] = [];
  const cleanups: (() => void)[] = [];
  function memo<T>(create: () => T, deps?: unknown[]): T {
    const index = cursor++;
    const old = slots[index] as { value: T; deps?: unknown[] } | undefined;
    if (!old || !deps || !old.deps || deps.some((d, i) => !Object.is(d, old.deps![i]))) {
      slots[index] = { value: create(), deps };
    }
    return (slots[index] as { value: T }).value;
  }
  return {
    reset() { slots = []; cursor = 0; pending = []; cleanups.length = 0; },
    render() { cursor = 0; },
    flush() { const effects = pending; pending = []; effects.forEach(fn => fn()); },
    unmount() { cleanups.forEach(fn => fn?.()); },
    useState<T>(initial: T) {
      const index = cursor++;
      if (!(index in slots)) slots[index] = initial;
      return [slots[index], (value: T) => { slots[index] = value; }];
    },
    useRef<T>(initial: T) { return memo(() => ({ current: initial }), []); },
    useCallback<T>(fn: T, deps: unknown[]) { return memo(() => fn, deps); },
    useEffect(effect: () => (() => void) | void, deps?: unknown[]) {
      const index = cursor;
      memo(() => {
        pending.push(() => {
          cleanups[index]?.();
          cleanups[index] = effect() ?? (() => {});
        });
      }, deps);
    },
  };
});
vi.mock("react", () => hooks);

const repository = vi.hoisted(() => ({ get: vi.fn(), retry: vi.fn(), remove: vi.fn() }));
const router = vi.hoisted(() => ({ replace: vi.fn(), refresh: vi.fn() }));
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({ page: repository }) }));
vi.mock("next/navigation", () => ({ useParams: () => ({ id: "page" }), useRouter: () => router }));
vi.mock("@/ui/shared", () => ({
  Button: "button", Card: "card", Chip: "chip", ErrorText: "error", LinkButton: "link", PageTitle: "title", Spinner: "spinner",
}));
vi.mock("@/ui/shared/delete-button", () => ({ DeleteButton: "delete" }));
vi.mock("./page-body", () => ({ PageBody: "body" }));
vi.mock("./page-export", () => ({ PageExport: "export" }));
vi.mock("./page-progress", () => ({ PageProgress: "progress" }));
vi.mock("./page-report", () => ({ PageReport: "report" }));
import PageResultPage from "./page-result-page";

type Element = ReactElement<Record<string, unknown>>;
function render() {
  hooks.render();
  const page = PageResultPage();
  hooks.flush();
  return page;
}
function elements(node: unknown): Element[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const element = node as Element;
  return [element, ...elements(element.props.children), ...elements(element.props.action)];
}
const find = (page: unknown, type: unknown) => elements(page).find(element => element.type === type);
async function settle() { for (let i = 0; i < 6; i++) await Promise.resolve(); }
beforeEach(() => { hooks.reset(); vi.resetAllMocks(); vi.useFakeTimers(); });
afterEach(() => { hooks.unmount(); vi.useRealTimers(); });
const running: PageView = { id: "page", productId: "prod", kind: "DETAIL", status: "RUNNING", stage: "COPY", title: null };

test("만드는 중에는 진행 단계를 보이고 2초마다 다시 읽다가 완료되면 멈추고 결과를 보인다", async () => {
  repository.get.mockResolvedValueOnce(running).mockResolvedValueOnce({ ...running, stage: "REVIEW" })
    .mockResolvedValue({ ...running, status: "DONE", title: "텀블러 상세", report: { passed: true, findings: [] } });
  expect(find(render(), "spinner")).toBeDefined();
  await settle();
  const first = render();
  expect(find(first, "title")?.props).toMatchObject({ title: "상세페이지", sub: "상세페이지" });
  expect((find(first, "progress")?.props.page as PageView).stage).toBe("COPY");
  expect(elements(first).some(e => typeof e.type === "function")).toBe(false);
  await vi.advanceTimersByTimeAsync(2000);
  expect((find(render(), "progress")?.props.page as PageView).stage).toBe("REVIEW");
  await vi.advanceTimersByTimeAsync(2000);
  const done = render();
  expect(find(done, "progress")).toBeUndefined();
  expect(find(done, "title")?.props.title).toBe("텀블러 상세");
  expect(elements(done).some(e => typeof e.type === "function")).toBe(true);
  await vi.advanceTimersByTimeAsync(10000);
  expect(repository.get).toHaveBeenCalledTimes(3);
});

test("실패하면 오류 글과 다시 만들기를 보이고, 누르면 다시 만들기를 부른 뒤 다시 읽는다", async () => {
  repository.get.mockResolvedValueOnce({ ...running, status: "FAILED", error: "AI가 답하지 않았어요" }).mockResolvedValue(running);
  repository.retry.mockResolvedValue({ id: "page" });
  render();
  await settle();
  const failed = render();
  expect(elements(failed).map(e => e.props.children)).toContain("AI가 답하지 않았어요");
  expect(find(failed, "progress")).toBeUndefined();
  const retry = find(failed, "button")!;
  expect(retry.props.children).toBe("다시 만들기");
  (retry.props.onClick as () => void)();
  await settle();
  expect(repository.retry).toHaveBeenCalledWith({ id: "page" });
  expect(router.replace).not.toHaveBeenCalled();
  expect(find(render(), "progress")).toBeDefined();
});

test("다시 만들기가 새 번호를 주면 그 화면으로 옮긴다", async () => {
  repository.get.mockResolvedValue({ ...running, status: "FAILED" });
  repository.retry.mockResolvedValue({ id: "next" });
  render();
  await settle();
  (find(render(), "button")!.props.onClick as () => void)();
  await settle();
  expect(router.replace).toHaveBeenCalledWith("/pages/next");
});

test("지우기는 DELETE를 부르고 제품 화면으로 돌아간다", async () => {
  repository.get.mockResolvedValue({ ...running, status: "DONE", report: { passed: true } });
  repository.remove.mockResolvedValue(undefined);
  render();
  await settle();
  const button = find(render(), "delete")!;
  expect(button.props.label).toBe("상세페이지 삭제");
  await (button.props.onDelete as () => Promise<void>)();
  expect(repository.remove).toHaveBeenCalledWith({ id: "page" });
  (button.props.onDeleted as () => void)();
  expect(router.replace).toHaveBeenCalledWith("/products/prod");
});
