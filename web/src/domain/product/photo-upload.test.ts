import { expect, it } from "vitest";
import { MAX_PHOTO_BYTES, photoUploadSize, requirePhotoBytes } from "./photo-upload";
it.each([[4000, 3000, 2000, 1500], [3000, 4000, 1500, 2000], [800, 600, 800, 600], [2000, 1600, 2000, 1600]])(
  "%i×%i 사진을 %i×%i로 맞춘다", (width, height, w, h) => {
    expect(photoUploadSize(width, height)).toEqual({ width: w, height: h });
  },
);
it("15MB까지 통과하고 1바이트라도 넘으면 거절한다", () => {
  expect(() => requirePhotoBytes(MAX_PHOTO_BYTES)).not.toThrow();
  expect(() => requirePhotoBytes(MAX_PHOTO_BYTES + 1)).toThrow("사진이 너무 커요. 한 장에 15MB까지 올릴 수 있어요");
});
