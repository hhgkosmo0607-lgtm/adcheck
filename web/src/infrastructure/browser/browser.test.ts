import { afterEach, expect, it, vi } from "vitest";
import { browserFeatures } from "./browser";

afterEach(() => vi.unstubAllGlobals());

it("브랜드 저장이 차단되면 기본 브랜드를 쓸 수 있다", () => {
  vi.stubGlobal("localStorage", {
    getItem() { throw Error("저장 차단"); },
    setItem() { throw Error("저장 차단"); },
  });
  expect(browserFeatures.lastBrand()).toBeNull();
  expect(() => browserFeatures.rememberBrand("b")).not.toThrow();
});

it("클립보드 복사를 기다리지 않고 같은 누름 안에서 공유를 연다", async () => {
  let finishCopy!: () => void;
  const events: string[] = [];
  const writeText = vi.fn(() => {
    events.push("복사");
    return new Promise<void>((resolve) => { finishCopy = resolve; });
  });
  const share = vi.fn(async () => { events.push("공유"); });
  vi.stubGlobal("navigator", { clipboard: { writeText }, share });
  const files = [new File(["사진"], "card.jpg", { type: "image/jpeg" })];
  const result = browserFeatures.shareFiles(files, "캡션");
  expect(events).toEqual(["복사", "공유"]);
  expect(writeText).toHaveBeenCalledWith("캡션");
  expect(share).toHaveBeenCalledWith({ files, title: "애드체크 광고 카드" });
  finishCopy();
  expect(await result).toBe("copied");
});

it("복사 실패가 공유 성공을 막지 않는다", async () => {
  vi.stubGlobal("navigator", {
    clipboard: { writeText: vi.fn(async () => { throw Error("복사 차단"); }) },
    share: vi.fn(async () => {}),
  });
  expect(await browserFeatures.shareFiles([], "캡션")).toBe("shared");
});

it("사용자가 공유 창을 닫으면 취소로 돌려준다", async () => {
  vi.stubGlobal("navigator", { share: vi.fn(async () => { throw new DOMException("닫기", "AbortError"); }) });
  expect(await browserFeatures.shareFiles([], "캡션")).toBe("cancelled");
});

it("공유 실패는 화면에서 오류를 안내할 수 있게 전달한다", async () => {
  vi.stubGlobal("navigator", { share: vi.fn(async () => { throw Error("공유 실패"); }) });
  await expect(browserFeatures.shareFiles([], "캡션")).rejects.toThrow("공유 실패");
});

it("서식 포함 복사는 서버 응답을 기다리지 않고 html·글을 한 항목으로 넘긴다", async () => {
  const write = vi.fn(async (items: { parts: Record<string, Blob | Promise<Blob>> }[]) => { await Promise.all(Object.values(items[0].parts)); });
  vi.stubGlobal("ClipboardItem", class { constructor(readonly parts: Record<string, Blob | Promise<Blob>>) {} });
  vi.stubGlobal("navigator", { clipboard: { write } });
  let answer!: (html: string) => void;
  const copied = browserFeatures.copyRich(new Promise<string>(resolve => { answer = resolve; }), Promise.resolve("제목"));
  expect(write).toHaveBeenCalledOnce();
  answer("<h2>제목</h2>");
  await copied;
  const parts = write.mock.calls[0][0][0].parts;
  expect(await (await parts["text/html"]).text()).toBe("<h2>제목</h2>");
  expect(await (await parts["text/plain"]).text()).toBe("제목");
});

it("복사할 글을 서버가 거절하면 그 오류를 그대로 알린다", async () => {
  vi.stubGlobal("ClipboardItem", class { constructor(readonly parts: Record<string, Blob | Promise<Blob>>) {} });
  vi.stubGlobal("navigator", { clipboard: { write: vi.fn(async () => { throw new DOMException("복사 실패", "NotAllowedError"); }) } });
  const refused = new Error("검수를 통과하지 못했어요");
  await expect(browserFeatures.copyText(Promise.reject(refused))).rejects.toBe(refused);
  await expect(browserFeatures.copyRich(Promise.reject(refused), Promise.reject(refused))).rejects.toBe(refused);
});

it("글 내려받기는 지정한 이름의 파일로 저장한다", () => {
  const link = { href: "", download: "", click: vi.fn() };
  vi.stubGlobal("document", { createElement: vi.fn(() => link) });
  const create = vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:test");
  const revoke = vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => {});
  try {
    browserFeatures.saveText("글.md", "# 제목", "text/markdown");
    expect(link).toMatchObject({ href: "blob:test", download: "글.md" });
    expect(link.click).toHaveBeenCalledOnce();
    expect((create.mock.calls[0][0] as Blob).type).toBe("text/markdown;charset=utf-8");
  } finally {
    create.mockRestore(); revoke.mockRestore();
  }
});
