import { describe, expect, it } from "vitest";
import { brandMark, DEFAULT_BRAND_COLOR } from "./brand-mark";

describe("brandMark", () => {
  it("로고가 있으면 로고", () => {
    expect(brandMark({ logoUrl: "https://x/logo.png", design: { primaryColor: "#123456" } })).toEqual({ kind: "logo", url: "https://x/logo.png" });
  });
  it("로고가 없으면 대표 색", () => {
    expect(brandMark({ logoUrl: null, design: { primaryColor: "#123456" } })).toEqual({ kind: "color", color: "#123456" });
  });
  it("색도 없으면 기본 남색", () => {
    expect(brandMark({})).toEqual({ kind: "color", color: DEFAULT_BRAND_COLOR });
  });
});
