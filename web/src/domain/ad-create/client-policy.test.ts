import { describe, expect, it } from "vitest";
import { defaultOptions, effectiveOptions, layoutAvailable } from "./options";
import { photoGuide, photoPreparation } from "./photo-guide";
import { adReady, selectedTemplate } from "./preparation";

describe("화면 정책의 기존 우선순위", () => {
  it("혼합형 보정이 앱 장르보다 먼저이며 저장한 선택은 보존한다", () => {
    const saved = { ...defaultOptions(undefined), photoUse: "ALL" as const, textLayout: "OVERLAY" as const };
    expect(effectiveOptions(saved, "MIXED", "APP")).toEqual({ ...saved, photoUse: "AUTO", textLayout: "AUTO", showPrice: false });
    expect(effectiveOptions(saved, "APP_SHOWCASE", "APP").textLayout).toBe("SEPARATE");
    expect(effectiveOptions(saved, "PRODUCT_INTRO", "GOODS")).toBe(saved);
    expect(saved.textLayout).toBe("OVERLAY");
  });
  it("앱 장르는 사진과 글 따로만 고를 수 있다", () => {
    expect(layoutAvailable("APP", "OVERLAY")).toBe(false);
    expect(layoutAvailable("APP", "SEPARATE")).toBe(true);
    expect(layoutAvailable("GOODS", "OVERLAY")).toBe(true);
  });
  it("배치에 자동이 없다: 기억된 자동은 구성 기본 배치로 보낸다", () => {
    const remembered = { photoUse: "AUTO", textLayout: "AUTO", showPrice: true, cutout: false } as const;
    expect(effectiveOptions(remembered, "FASHION_LOOK", "FASHION").textLayout).toBe("OVERLAY");
    expect(effectiveOptions(remembered, "PRODUCT_INTRO", "GOODS").textLayout).toBe("SEPARATE");
    expect(effectiveOptions(remembered, "MIXED", "GOODS").textLayout).toBe("AUTO");
  });
  it("웹 촬영 안내는 앱 캡처가 혼합형·사진만보다 먼저다", () => {
    for (const template of ["MIXED", "PHOTO_ONLY"] as const) {
      expect(photoGuide("APP", template, "AUTO")[0]).toBe("표지: 서비스의 핵심이 보이는 메인 화면 캡처 1장");
      expect(photoGuide("GOODS", template, "OVERLAY").join(" ")).not.toContain("사진 위에 글:");
    }
    expect(photoPreparation("APP", "INFO")).toContain("화면 캡처");
  });
  it("기본 룩북형과 장르·주제 예외를 선택하고 직접 고른 값은 유지한다", () => {
    for (const genre of ["GOODS", "FASHION", "BEAUTY", "FOOD", null] as const) {
      for (const count of [0, 1, 2, 8]) expect(selectedTemplate(null, genre, "PRODUCTS", count)).toBe("FASHION_LOOK");
      expect(selectedTemplate("INFO", genre, "PRODUCTS", 1)).toBe("INFO");
      expect(selectedTemplate(null, genre, "TOPIC", 0)).toBe("INFO");
    }
    expect(selectedTemplate(null, "APP", "PRODUCTS", 1)).toBe("APP_SHOWCASE");
  });
  it("식품 촬영 안내에 음식과 포장 표시가 들어간다", () => {
    const guide = photoGuide("FOOD", "FASHION_LOOK", "AUTO").join(" ");
    expect(guide).toContain("음식");
    expect(guide).toContain("원재료·영양정보");
    expect(guide).not.toContain("손잡이");
  });
  it("제품이 늘면 단일 제품 구성을 해제하고 주제는 정보형을 쓴다", () => {
    expect(selectedTemplate("MIXED", "GOODS", "PRODUCTS", 2)).toBe("PRODUCT_INTRO");
    expect(selectedTemplate("PHOTO_ONLY", "APP", "TOPIC", 0)).toBe("INFO");
  });
  it("주제 자료와 제품별 근거·첫 강조 특징을 각각 확인한다", () => {
    const details = { p1: { facts: [{ code: "f1", evidence: "직접 확인" }] }, p2: { facts: [{ code: "f2", evidence: " " }] } };
    expect(adReady("TOPIC", "주제", "자료", [], {}, {})).toBe(true);
    expect(adReady("TOPIC", "주제", " ", [], {}, {})).toBe(false);
    expect(adReady("PRODUCTS", "", "", ["p1"], details, { p1: "f1" })).toBe(true);
    expect(adReady("PRODUCTS", "", "", ["p1"], details, { p1: "missing" })).toBe(false);
    expect(adReady("PRODUCTS", "", "", ["p1", "p2"], details, {})).toBe(false);
  });
});
