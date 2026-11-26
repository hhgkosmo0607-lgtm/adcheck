import { expect, it } from "vitest";
import { autoColorFromPixels, averageColor, cardColor, paletteFromPixels } from "./palette";

it("흰 글자에 맞춰 밝은 색만 어둡게 보정한다", () => {
  expect(cardColor("#1f2a44")).toEqual({ color: "#1F2A44", adjusted: false });
  expect(cardColor("#FFFFFF")).toEqual({ color: "#747474", adjusted: true });
});
it("투명·흰색·검정을 빼고 색상별로 묶는다", () => {
  expect(paletteFromPixels([new Uint8ClampedArray([255,255,255,255, 0,0,0,255, 255,0,0,0, 200,30,30,255, 200,30,30,255, 30,30,200,255])])).toEqual(["#C81E1E", "#1E1EC8"]);
  expect(paletteFromPixels([])).toEqual([]);
});
it("색이 적은 사진은 기본색으로 넘기고 유색 사진은 어두운 톤을 낸다", () => {
  expect(autoColorFromPixels(new Uint8ClampedArray(1600).fill(128))).toBeNull();
  expect(autoColorFromPixels(new Uint8ClampedArray([200,30,30,255]))).toBe("#541C1C");
});
it("스포이트는 픽셀 평균을 반올림해 대문자 코드로 쓴다", () => {
  expect(averageColor(new Uint8ClampedArray([20,40,60,255, 40,60,80,255]))).toBe("#1E3246");
});
