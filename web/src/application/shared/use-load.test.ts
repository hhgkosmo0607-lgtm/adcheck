import { beforeEach, expect, test, vi } from "vitest";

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
import { useLoad } from "./use-load";

function deferred() {
  let resolve!: (value: string) => void;
  let reject!: (error: Error) => void;
  const promise = new Promise<string>((yes, no) => { resolve = yes; reject = no; });
  return { promise, resolve, reject };
}
function RenderLoad(load: () => Promise<string>, deps: unknown[] = []) {
  hooks.render();
  const result = useLoad(load, deps);
  hooks.flush();
  return result;
}
async function settle() { await Promise.resolve(); await Promise.resolve(); }
beforeEach(() => hooks.reset());

for (const failed of [false, true]) {
  test(`늦게 끝난 이전 요청의 ${failed ? "오류" : "결과"}는 최신 결과를 덮지 않는다`, async () => {
    const old = deferred();
    const latest = deferred();
    const load = vi.fn().mockReturnValueOnce(old.promise).mockReturnValue(latest.promise);
    const state = RenderLoad(load);
    const reloaded = state.reload();
    latest.resolve("최신");
    await reloaded;
    if (failed) old.reject(new Error("이전 오류")); else old.resolve("이전");
    await settle();
    expect(RenderLoad(load)).toMatchObject({ data: "최신", error: null, loading: false });
  });
}

test("이전 요청이 끝나도 최신 요청이 진행 중이면 loading은 유지한다", async () => {
  const old = deferred();
  const latest = deferred();
  const load = vi.fn().mockReturnValueOnce(old.promise).mockReturnValue(latest.promise);
  const state = RenderLoad(load);
  const reloaded = state.reload();
  old.resolve("이전");
  await settle();
  expect(RenderLoad(load)).toMatchObject({ data: null, error: null, loading: true });
  latest.reject(new Error("최신 오류"));
  await reloaded;
  expect(RenderLoad(load)).toMatchObject({ data: null, error: new Error("최신 오류"), loading: false });
});

test("의존 값 변경은 이전 요청을 무효로 하고 최신 함수를 호출한다", async () => {
  const old = deferred();
  const latest = deferred();
  RenderLoad(() => old.promise, ["이전"]);
  const load = vi.fn(() => latest.promise);
  RenderLoad(load, ["최신"]);
  old.resolve("이전");
  await settle();
  expect(RenderLoad(load, ["최신"])).toMatchObject({ data: null, loading: true });
  latest.resolve("최신");
  await settle();
  expect(RenderLoad(load, ["최신"]).data).toBe("최신");
  expect(load).toHaveBeenCalledTimes(1);
});

test("다시 불러오면 loading을 켜고 성공하면 이전 오류를 지운다", async () => {
  const load = vi.fn().mockRejectedValueOnce(new Error("조회 실패")).mockResolvedValue("성공");
  RenderLoad(load);
  await settle();
  const state = RenderLoad(load);
  expect(state.loading).toBe(false);
  const reloaded = state.reload();
  expect(RenderLoad(load).loading).toBe(true);
  await reloaded;
  expect(RenderLoad(load)).toMatchObject({ data: "성공", error: null, loading: false });
});

test("화면을 닫은 뒤 도착한 응답은 상태에 반영하지 않는다", async () => {
  const response = deferred();
  const load = () => response.promise;
  RenderLoad(load);
  hooks.unmount();
  response.resolve("닫힌 화면");
  await settle();
  expect(RenderLoad(load)).toMatchObject({ data: null, error: null, loading: true });
});
