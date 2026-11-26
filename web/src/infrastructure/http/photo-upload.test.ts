import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { preparePhoto } from "./photo-upload";
import { MAX_PHOTO_BYTES } from "@/domain/product/photo-upload";
let width = 4000, height = 3000;
const drawImage = vi.fn(), fillRect = vi.fn(), toBlob = vi.fn();
const revoke = vi.spyOn(URL, "revokeObjectURL");
beforeEach(() => {
  vi.stubGlobal("Image", class { naturalWidth = width; naturalHeight = height; decode() { return Promise.resolve(); } });
  vi.stubGlobal("document", { createElement: () => ({ width: 0, height: 0, getContext: () => ({ drawImage, fillRect }), toBlob }) });
  toBlob.mockImplementation((callback: (blob: Blob) => void, type: string) => callback(new Blob(["reduced"], { type })));
});
afterEach(() => { vi.unstubAllGlobals(); vi.clearAllMocks(); width = 4000; height = 3000; });
it.each(["image/jpeg", "image/png", "image/webp"])("%s를 줄이고 PNG 투명도를 보존한다", async type => {
  const result = await preparePhoto(new File(["source"], "photo.webp", { type }));
  expect(result.type).toBe(type === "image/png" ? "image/png" : "image/jpeg");
  expect(toBlob).toHaveBeenCalledWith(expect.any(Function), result.type, 0.9);
  expect(drawImage).toHaveBeenCalledWith(expect.anything(), 0, 0, 2000, 1500);
  expect(fillRect).toHaveBeenCalledTimes(type === "image/png" ? 0 : 1);
  expect(revoke).toHaveBeenCalledOnce();
});
it("작은 사진은 같은 파일을 반환한다", async () => {
  width = 800; height = 600;
  const file = new File(["source"], "photo.png", { type: "image/png" });
  expect(await preparePhoto(file)).toBe(file);
  expect(toBlob).not.toHaveBeenCalled();
});
it("줄인 뒤에도 15MB를 넘으면 거절한다", async () => {
  toBlob.mockImplementation((callback: (blob: Blob) => void) => callback(new Blob([new Uint8Array(MAX_PHOTO_BYTES + 1)])));
  await expect(preparePhoto(new File(["source"], "p.png", { type: "image/png" }))).rejects.toThrow("15MB");
  expect(revoke).toHaveBeenCalledOnce();
});
it("줄이지 않는 사진도 15MB를 넘으면 거절한다", async () => {
  width = 800; height = 600;
  await expect(preparePhoto(new File([new Uint8Array(MAX_PHOTO_BYTES + 1)], "p.png", { type: "image/png" }))).rejects.toThrow("15MB");
});
it("브라우저가 못 읽는 사진은 그대로 보낸다", async () => {
  vi.stubGlobal("Image", class { decode() { return Promise.reject(new Error("EncodingError")); } });
  const file = new File(["source"], "photo.heic", { type: "image/heic" });
  expect(await preparePhoto(file)).toBe(file);
  expect(toBlob).not.toHaveBeenCalled();
});
