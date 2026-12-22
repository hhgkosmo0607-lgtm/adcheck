import { beforeEach, expect, test, vi } from "vitest";
import type { PageView } from "@/domain/page/types";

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
const repository = vi.hoisted(() => ({ patchBlock: vi.fn(), reorderSections: vi.fn(), removeSection: vi.fn(), changeSectionPhoto: vi.fn(), anotherStockPhoto: vi.fn(), recheck: vi.fn() }));
vi.mock("react", () => hooks);
vi.mock("../repositories", () => ({ useRepositories: () => ({ page: repository }) }));
import { usePageEditor } from "./use-page-editor";

const page: PageView = {
  id: "p1", productId: "prod", kind: "BLOG", status: "DONE", title: "제목",
  sections: [
    { kind: "INTRO", blocks: [{ type: "TEXT", text: "용량은 350ml예요.", factIds: ["F1"] }] },
    { kind: "BODY", photoId: "ph1", blocks: [{ type: "TEXT", text: "본문" }] },
  ],
  report: { passed: false, findings: [{ rule: "NUMBER", severity: "FAIL", sectionIndex: 0, blockIndex: 0, found: "350ml", suggest: "500ml" }] },
};
const fixed: PageView = { ...page, report: { passed: true, findings: [] } };
const changed = vi.fn();
function RenderEditor() { hooks.render(); return usePageEditor(page, changed); }
const editor = RenderEditor;
beforeEach(() => {
  hooks.reset();
  vi.resetAllMocks();
  repository.patchBlock.mockResolvedValue(fixed);
  repository.reorderSections.mockResolvedValue(fixed);
  repository.removeSection.mockResolvedValue(fixed);
  repository.changeSectionPhoto.mockResolvedValue(fixed);
  repository.recheck.mockResolvedValue(fixed);
});

test("검수 제안은 블록 글의 틀린 낱말을 바꿔 PATCH하고 응답으로 화면을 바꾼다", async () => {
  expect(await editor().applyFix(page.report!.findings![0])).toBe(true);
  expect(repository.patchBlock).toHaveBeenCalledWith({ id: "p1" }, { sectionIndex: 0, blockIndex: 0, text: "용량은 500ml예요." });
  expect(changed).toHaveBeenCalledWith(fixed);
});

test("바꿀 값이 없거나 글에 그 낱말이 없으면 보내지 않는다", async () => {
  expect(await editor().applyFix({ rule: "NUMBER", severity: "FAIL", sectionIndex: 0, blockIndex: 0, found: "없는 말", suggest: "500ml" })).toBe(false);
  expect(await editor().applyFix({ rule: "MEDICAL", severity: "FAIL", sectionIndex: 0, blockIndex: 0, found: "350ml" })).toBe(false);
  expect(repository.patchBlock).not.toHaveBeenCalled();
});

test("직접 고친 글은 바뀐 때만 보내고, 지우기는 remove로 보낸다", async () => {
  expect(await editor().edit(0, 0, "용량은 350ml예요.")).toBe(true);
  expect(repository.patchBlock).not.toHaveBeenCalled();
  expect(await editor().edit(0, 0, "용량은 500ml예요. ")).toBe(true);
  expect(repository.patchBlock).toHaveBeenLastCalledWith({ id: "p1" }, { sectionIndex: 0, blockIndex: 0, text: "용량은 500ml예요." });
  expect(await editor().remove(0, 0)).toBe(true);
  expect(repository.patchBlock).toHaveBeenLastCalledWith({ id: "p1" }, { sectionIndex: 0, blockIndex: 0, remove: true });
});

test("저장 실패는 화면을 그대로 두고 오류를 알린다. 처리 중에는 겹쳐 보내지 않는다", async () => {
  const error = new Error("저장 실패");
  let fail!: (e: Error) => void;
  repository.patchBlock.mockReturnValue(new Promise((_, reject) => { fail = reject; }));
  const first = editor().remove(0, 0);
  expect(editor().busy).toBe("page-block-0-0");
  expect(await editor().remove(0, 0)).toBe(false);
  expect(repository.patchBlock).toHaveBeenCalledTimes(1);
  fail(error);
  expect(await first).toBe(false);
  expect(editor()).toMatchObject({ busy: null, error });
  expect(changed).not.toHaveBeenCalled();
});

test("구역 옮기기는 한 칸 바꾼 순서를 보내고, 끝에서 더 옮기면 보내지 않는다", async () => {
  expect(await editor().moveSection(1, -1)).toBe(true);
  expect(repository.reorderSections).toHaveBeenCalledWith({ id: "p1" }, [1, 0]);
  expect(changed).toHaveBeenCalledWith(fixed);
  expect(await editor().moveSection(1, 1)).toBe(false);
  expect(repository.reorderSections).toHaveBeenCalledTimes(1);
});

test("구역 지우기와 사진 바꾸기는 구역 번호로 보낸다. 지금 사진과 같으면 보내지 않는다", async () => {
  expect(await editor().removeSection(1)).toBe(true);
  expect(repository.removeSection).toHaveBeenCalledWith({ id: "p1", index: 1 });
  expect(await editor().changePhoto(1, "ph1")).toBe(true);
  expect(repository.changeSectionPhoto).not.toHaveBeenCalled();
  expect(await editor().changePhoto(1, null)).toBe(true);
  expect(repository.changeSectionPhoto).toHaveBeenLastCalledWith({ id: "p1", index: 1 }, null);
  expect(await editor().changePhoto(0, "ph1")).toBe(true);
  expect(repository.changeSectionPhoto).toHaveBeenLastCalledWith({ id: "p1", index: 0 }, "ph1");
});

test("제품 사진 번호가 없어도 참고 이미지 교체와 빼기를 서버에 보낸다", async () => {
  const stockPhoto = { provider: "Pexels", providerPhotoId: "7", photographer: "이름", photographerUrl: "/author", photoPageUrl: "/photo", imageUrl: "/sky.jpg", stock: true };
  const post: PageView = { ...page, sections: [{ kind: "INTRO" }, { kind: "BODY", stockPhoto }] };
  function RenderStock() { hooks.render(); return usePageEditor(post, changed); }
  repository.anotherStockPhoto.mockResolvedValue(fixed);
  expect(await RenderStock().anotherStockPhoto(1)).toBe(true);
  expect(repository.anotherStockPhoto).toHaveBeenCalledWith({ id: "p1", index: 1 });
  expect(await RenderStock().changePhoto(1, null)).toBe(true);
  expect(repository.changeSectionPhoto).toHaveBeenCalledWith({ id: "p1", index: 1 }, null);
});

test("다시 검수는 글을 고치지 않고 서버에 재검수를 부탁해 새 결과로 화면을 바꾼다", async () => {
  expect(await editor().recheck()).toBe(true);
  expect(repository.recheck).toHaveBeenCalledWith({ id: "p1" });
  expect(repository.patchBlock).not.toHaveBeenCalled();
  expect(changed).toHaveBeenCalledWith(fixed);
});
