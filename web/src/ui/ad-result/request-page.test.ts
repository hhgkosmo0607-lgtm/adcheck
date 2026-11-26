import { afterEach, beforeEach, expect, test, vi } from "vitest";
import type { ReactElement } from "react";
import type { RequestView } from "@/application/shared/types";

// DOM 없이 훅의 상태·효과 정리 순서를 실행한다. 응답 순서는 테스트가 직접 정한다.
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

const repository = vi.hoisted(() => ({ get: vi.fn() }));
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({ request: repository }) }));
vi.mock("next/navigation", () => ({ useParams: () => ({ id: "request" }), useRouter: () => ({ replace: vi.fn(), refresh: vi.fn() }) }));
vi.mock("@/ui/ad-result/brief-questions", () => ({ BriefQuestions: "questions", BriefSummary: "summary" }));
vi.mock("@/ui/ad-result/preview", () => ({ Preview: "preview" }));
vi.mock("@/ui/ad-result/progress", () => ({ Progress: "progress" }));
vi.mock("@/ui/shared", () => ({
  Button: "button", Card: "card", Chip: "chip", ErrorText: "error", PageTitle: "title", Spinner: "spinner",
}));
vi.mock("@/ui/shared/delete-button", () => ({ DeleteButton: "delete", adDeleteMessage: "삭제 안내" }));
import RequestPage from "./request-page";

function deferred() {
  let resolve!: (value: RequestView) => void;
  let reject!: (error: Error) => void;
  const promise = new Promise<RequestView>((yes, no) => { resolve = yes; reject = no; });
  return { promise, resolve, reject };
}
function render() {
  hooks.render();
  const page = RequestPage();
  hooks.flush();
  return page;
}
function elements(node: unknown): ReactElement<Record<string, unknown>>[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const element = node as ReactElement<Record<string, unknown>>;
  return [element, ...elements(element.props.children)];
}
function find(page: unknown, type: string) {
  return elements(page).find(element => element.type === type);
}
async function settle() { await Promise.resolve(); await Promise.resolve(); }
beforeEach(() => { hooks.reset(); repository.get.mockReset(); vi.useFakeTimers(); });
afterEach(() => { hooks.unmount(); vi.useRealTimers(); });
const running: RequestView = { id: "request", productName: "광고", status: "RUNNING", stage: "PLAN" };

test("첫 조회에만 스피너를 보이고 느린 재조회 중에도 제목·진행 단계를 유지한다", async () => {
  const first = deferred();
  const next = deferred();
  repository.get.mockReturnValueOnce(first.promise).mockReturnValue(next.promise);
  expect(find(render(), "spinner")).toBeDefined();
  first.resolve(running);
  await settle();
  render();
  await vi.advanceTimersByTimeAsync(2000);
  const pending = render();
  expect(find(pending, "spinner")).toBeUndefined();
  expect(find(pending, "title")?.props.title).toBe("광고");
  expect(find(pending, "progress")?.props.stage).toBe("PLAN");
  await vi.advanceTimersByTimeAsync(6000);
  expect(repository.get).toHaveBeenCalledTimes(2);
  next.resolve({ ...running, stage: "COPY" });
  await settle();
  expect(find(render(), "progress")?.props.stage).toBe("COPY");
});

test("재조회 실패에도 진행 화면을 유지하고 다음 성공 때 오류를 지운다", async () => {
  repository.get.mockResolvedValueOnce(running).mockRejectedValueOnce(new Error("조회 실패"))
    .mockResolvedValue({ ...running, stage: "REVIEW" });
  render();
  await settle();
  render();
  await vi.advanceTimersByTimeAsync(2000);
  const failed = render();
  expect(find(failed, "progress")).toBeDefined();
  expect(find(failed, "spinner")).toBeUndefined();
  expect(find(failed, "error")).toBeDefined();
  await vi.advanceTimersByTimeAsync(2000);
  const recovered = render();
  expect(find(recovered, "error")).toBeUndefined();
  expect(find(recovered, "progress")?.props.stage).toBe("REVIEW");
});

test("제작 완료 뒤에는 다음 조회를 하지 않는다", async () => {
  repository.get.mockResolvedValueOnce(running).mockResolvedValue({ ...running, status: "DONE" });
  render();
  await settle();
  render();
  await vi.advanceTimersByTimeAsync(2000);
  expect(find(render(), "progress")).toBeUndefined();
  await vi.advanceTimersByTimeAsync(10000);
  expect(repository.get).toHaveBeenCalledTimes(2);
});

test("화면을 닫은 뒤 늦게 끝난 조회는 폴링을 다시 만들지 않는다", async () => {
  const next = deferred();
  repository.get.mockResolvedValueOnce(running).mockReturnValue(next.promise);
  render();
  await settle();
  render();
  await vi.advanceTimersByTimeAsync(2000);
  hooks.unmount();
  next.resolve(running);
  await settle();
  await vi.advanceTimersByTimeAsync(10000);
  expect(repository.get).toHaveBeenCalledTimes(2);
});

test("첫 조회 실패는 오류를 표시한다", async () => {
  repository.get.mockRejectedValue(new Error("첫 조회 실패"));
  render();
  await settle();
  const failed = render();
  expect(find(failed, "error")).toBeDefined();
  expect(find(failed, "progress")).toBeUndefined();
  expect(find(failed, "spinner")).toBeUndefined();
});
