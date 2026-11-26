import { expect, it, vi } from "vitest";
import type { ProductRepository } from "./ports";
import { uploadPhotos } from "./upload-photos";

it("동시에 세 장만 올리고 완료 순서와 무관하게 선택 순서를 저장한다", async () => {
  const releases: (() => void)[] = [];
  const finished: string[] = [];
  let active = 0;
  let max = 0;
  const repository = {
    uploadPhoto: vi.fn(async (_id: string, file: File) => {
      active++;
      max = Math.max(max, active);
      await new Promise<void>(resolve => releases.push(resolve));
      active--;
      finished.push(file.name);
      return { id: file.name };
    }),
    get: vi.fn(async () => ({ photos: [{ id: "old" }, ...finished.map(id => ({ id }))] })),
    reorderPhotos: vi.fn(async () => ({})),
  } as unknown as ProductRepository;
  const completed = vi.fn();
  const job = uploadPhotos(repository, "p", ["a", "b", "c", "d"].map(n => new File([n], n)), completed);
  expect(repository.uploadPhoto).toHaveBeenCalledTimes(3);
  releases[2]();
  await vi.waitFor(() => expect(repository.uploadPhoto).toHaveBeenCalledTimes(4));
  releases[3](); releases[1](); releases[0]();
  await job;
  expect(max).toBe(3);
  expect(completed).toHaveBeenCalledTimes(4);
  expect(repository.reorderPhotos).toHaveBeenCalledWith({ id: "p" }, { photoIds: ["old", "a", "b", "c", "d"] });
});
it("일부 실패해도 나머지를 기다리고 성공한 사진의 순서를 저장한다", async () => {
  const repository = {
    uploadPhoto: vi.fn(async (_id: string, f: File) => { if (f.name === "b") throw new Error("실패"); return { id: f.name }; }),
    get: vi.fn(async () => ({ photos: [{ id: "c" }, { id: "a" }] })),
    reorderPhotos: vi.fn(async () => ({})),
  } as unknown as ProductRepository;
  await expect(uploadPhotos(repository, "p", ["a", "b", "c"].map(n => new File([n], n)), vi.fn())).rejects.toThrow("실패");
  expect(repository.reorderPhotos).toHaveBeenCalledWith({ id: "p" }, { photoIds: ["a", "c"] });
});
