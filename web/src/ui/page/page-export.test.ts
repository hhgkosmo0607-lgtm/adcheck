import { beforeEach, expect, test, vi } from "vitest";
import type { ReactElement } from "react";
import { ApiError } from "@/application/shared/api-error";
import { EXPORT_BLOCKED } from "@/domain/page/export";
import type { PageView } from "@/domain/page/types";

// DOM 없이 화면 요소 트리만 본다. 내보내기 동작(usePageExport)은 진짜를 쓰고 저장소·브라우저만 가짜다.
const hooks = vi.hoisted(() => {
  let values: unknown[] = [], cursor = 0;
  return {
    reset() { values = []; cursor = 0; },
    render() { cursor = 0; },
    useState<T>(value: T) {
      const i = cursor++;
      if (!(i in values)) values[i] = value;
      return [values[i], (next: T) => { values[i] = next; }];
    },
  };
});
const repository = vi.hoisted(() => ({ export: vi.fn(), get: vi.fn() }));
const browser = vi.hoisted(() => ({ copyText: vi.fn(), copyRich: vi.fn(), saveText: vi.fn(), saveUrl: vi.fn() }));
vi.mock("react", () => hooks);
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({ page: repository, browser }) }));
vi.mock("@/ui/shared", () => ({ Button: "button", Card: "card", ErrorText: "error" }));
import { PageExport } from "./page-export";

type Element = ReactElement<Record<string, unknown>>;
function elements(node: unknown): Element[] {
  if (Array.isArray(node)) return node.flatMap(elements);
  if (!node || typeof node !== "object" || !("props" in node)) return [];
  const e = node as Element;
  return [e, ...elements(e.props.children)];
}
function render(page: PageView) {
  shown = page;
  hooks.render();
  const all = elements(PageExport({ page }));
  const buttons = all.filter(e => e.type === "button");
  return {
    all, buttons,
    texts: all.filter(e => typeof e.props.children === "string").map(e => e.props.children),
    click: (label: string) => (buttons.find(b => b.props.children === label)!.props.onClick as () => void)(),
  };
}
async function settle() { for (let i = 0; i < 12; i++) await Promise.resolve(); }
const blog: PageView = {
  id: "p1", productId: "prod", kind: "BLOG", status: "DONE", title: "텀블러 이야기",
  sections: [{ kind: "INTRO", blocks: [{ type: "TEXT", text: "가벼워요." }] }], report: { passed: true, findings: [] },
};
const detail: PageView = { ...blog, kind: "DETAIL", images: ["https://example.invalid/1.png", "https://example.invalid/2.png"] };
beforeEach(() => {
  hooks.reset(); vi.resetAllMocks();
  browser.copyText.mockImplementation(async (text: string | Promise<string>) => { await text; });
  browser.copyRich.mockImplementation(async (html: Promise<string>) => { await html; });
  browser.saveUrl.mockResolvedValue(undefined);
  // 재검수를 통과한 뒤 다시 읽는 서버의 글. 기본은 화면의 글과 같다
  repository.get.mockImplementation(async () => shown);
});
/** 마지막으로 그린 화면의 글 */
let shown: PageView;

test("검수를 통과하지 못하면 단추를 모두 막고 이유를 보여 준다", async () => {
  const failed = render({ ...blog, report: { passed: false, findings: [] } });
  expect(failed.buttons.map(b => [b.props.children, b.props.disabled])).toEqual([["글 복사", true], ["서식 포함 복사", true], [".md 내려받기", true]]);
  expect(failed.texts).toContain(EXPORT_BLOCKED);
  failed.click("서식 포함 복사");
  await settle();
  expect(repository.export).not.toHaveBeenCalled();
  expect(browser.copyRich).not.toHaveBeenCalled();
});

test("통과한 블로그는 글 복사·서식 포함 복사·md 내려받기를 한다", async () => {
  repository.export.mockImplementation(async ({ format }: { format: string }) => ({ format, content: format === "md" ? "# 제목" : "<h2>제목</h2>" }));
  const open = render(blog);
  expect(open.buttons.every(b => !b.props.disabled)).toBe(true);
  expect(open.texts).not.toContain(EXPORT_BLOCKED);
  open.click("글 복사");
  await settle();
  // 글 복사도 서버가 지금 사실로 다시 검수한 뒤에 복사한다 (누른 순간 시작하도록 약속째 넘긴다)
  expect(repository.export).toHaveBeenLastCalledWith({ id: "p1", format: "md" });
  expect(await browser.copyText.mock.calls[0][0]).toBe("텀블러 이야기\n\n가벼워요.");
  expect(render(blog).texts).toContain("글을 복사했어요");
  render(blog).click("서식 포함 복사");
  await settle();
  expect(repository.export).toHaveBeenLastCalledWith({ id: "p1", format: "html" });
  expect(await browser.copyRich.mock.calls[0][0]).toBe("<h2>제목</h2>");
  expect(await browser.copyRich.mock.calls[0][1]).toBe("텀블러 이야기\n\n가벼워요.");
  render(blog).click(".md 내려받기");
  await settle();
  expect(repository.export).toHaveBeenLastCalledWith({ id: "p1", format: "md" });
  expect(browser.saveText).toHaveBeenCalledWith("텀블러 이야기.md", "# 제목", "text/markdown");
});

test("상세페이지는 이미지를 순서대로 내려받고 HTML을 글로 복사한다", async () => {
  repository.export.mockResolvedValue({ format: "html", content: "<div>상세</div>" });
  expect(render(detail).buttons.map(b => b.props.children)).toEqual(["이미지 내려받기", "HTML 복사"]);
  render(detail).click("이미지 내려받기");
  await settle();
  // 이미지는 이미 그려진 파일이라, 서버 재검수를 통과한 뒤에만 내려받는다
  expect(repository.export).toHaveBeenCalledWith({ id: "p1", format: "html" });
  expect(browser.saveUrl.mock.calls).toEqual([["https://example.invalid/1.png", "텀블러 이야기-01.png"], ["https://example.invalid/2.png", "텀블러 이야기-02.png"]]);
  render(detail).click("HTML 복사");
  await settle();
  expect(await browser.copyText.mock.calls[0][0]).toBe("<div>상세</div>");
});

test("서버가 409를 주면 이유를 보이고, 그 글이 바뀔 때까지 단추를 막는다", async () => {
  repository.export.mockRejectedValue(new ApiError("검수를 통과하지 못했습니다", 409));
  render(blog).click(".md 내려받기");
  await settle();
  const refused = render(blog);
  expect(refused.texts).toContain(EXPORT_BLOCKED);
  expect(refused.buttons.every(b => b.props.disabled)).toBe(true);
  // 서버가 다시 검수해 막은 이유를 그대로 보인다
  expect(refused.all.find(e => e.type === "error")).toBeDefined();
  expect(browser.saveText).not.toHaveBeenCalled();
  // 고쳐서 글이 바뀌면 다시 내보낼 수 있다
  expect(render({ ...blog }).buttons.every(b => !b.props.disabled)).toBe(true);
});

test("그 밖의 오류는 오류 글로 보여 주고 다시 누를 수 있다", async () => {
  const error = new Error("서버에 연결할 수 없습니다");
  repository.export.mockRejectedValue(error);
  render(blog).click(".md 내려받기");
  await settle();
  const after = render(blog);
  expect(after.all.find(e => e.type === "error")?.props.error).toBe(error);
  expect(after.buttons.every(b => !b.props.disabled)).toBe(true);
});

test("막혔을 때 고칠 곳 보기를 이유 바로 옆에 두고, 통과하면 보이지 않는다", () => {
  const onShowFixes = vi.fn();
  hooks.render();
  const blocked = elements(PageExport({ page: { ...blog, report: { passed: false, findings: [] } }, onShowFixes })).filter(e => e.type === "button");
  expect(blocked.map(b => b.props.children)).toEqual(["고칠 곳 보기", "글 복사", "서식 포함 복사", ".md 내려받기"]);
  expect(blocked[0].props.disabled).toBeUndefined();
  (blocked[0].props.onClick as () => void)();
  expect(onShowFixes).toHaveBeenCalledTimes(1);
  hooks.render();
  const open = elements(PageExport({ page: blog, onShowFixes })).filter(e => e.type === "button");
  expect(open.map(b => b.props.children)).not.toContain("고칠 곳 보기");
});

test("글 복사·서식 포함 복사·이미지 내려받기도 서버가 409를 주면 복사·저장하지 않고 막는다", async () => {
  repository.export.mockRejectedValue(new ApiError("검수를 통과하지 못했습니다", 409));
  browser.copyText.mockImplementation(async (text: string | Promise<string>) => { await text; });
  const refused = vi.fn();
  for (const [page, label] of [[blog, "글 복사"], [blog, "서식 포함 복사"], [detail, "이미지 내려받기"]] as const) {
    hooks.reset();
    hooks.render();
    shown = page;
    const view = PageExport({ page, onRefused: refused });
    const button = elements(view).find(e => e.type === "button" && e.props.children === label)!;
    (button.props.onClick as () => void)();
    await settle();
    const after = render(page);
    expect(after.texts).toContain(EXPORT_BLOCKED);
    expect(after.buttons.every(b => b.props.disabled)).toBe(true);
  }
  expect(refused).toHaveBeenCalledTimes(3);
  // 복사할 글(평문 포함)은 거절된 약속이라 클립보드에 아무것도 쓰이지 않는다
  await expect(browser.copyText.mock.calls[0][0]).rejects.toBeInstanceOf(ApiError);
  await expect(browser.copyRich.mock.calls[0][1]).rejects.toBeInstanceOf(ApiError);
  expect(browser.saveUrl).not.toHaveBeenCalled();
});

test("재검수를 통과하면 서버에서 다시 읽은 글로 복사·내려받기를 한다 (다른 탭에서 고친 글)", async () => {
  repository.export.mockImplementation(async ({ format }: { format: string }) => ({ format, content: "<h2>새 제목</h2>" }));
  const newer: PageView = { ...blog, title: "새 제목", sections: [{ kind: "INTRO", blocks: [{ type: "TEXT", text: "새 글" }] }] };
  repository.get.mockResolvedValue(newer);
  render(blog).click("글 복사");
  await settle();
  expect(repository.get).toHaveBeenCalledWith({ id: "p1" });
  expect(await browser.copyText.mock.calls[0][0]).toBe("새 제목\n\n새 글");
  render(blog).click("서식 포함 복사");
  await settle();
  expect(await browser.copyRich.mock.calls[0][1]).toBe("새 제목\n\n새 글");

  hooks.reset();
  repository.get.mockResolvedValue({ ...detail, title: "새 상세", images: ["https://example.invalid/new.png"] });
  render(detail).click("이미지 내려받기");
  await settle();
  expect(browser.saveUrl.mock.calls).toEqual([["https://example.invalid/new.png", "새 상세-01.png"]]);
});
