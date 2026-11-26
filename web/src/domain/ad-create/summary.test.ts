import { describe, expect, it } from "vitest";
import { createSummary, type CreateSummaryInput } from "./summary";
import { defaultLook } from "./look";

const input: CreateSummaryInput = {
  brandName: "브랜드", productNames: ["제품"], mode: "PRODUCTS", topic: "", content: "", genre: "GOODS",
  template: "PRODUCT_INTRO", count: null, mixedCount: 5, photoCount: 3, look: defaultLook(undefined),
  ready: true, creativeProblem: null, templateProblem: null, target: "직장인", uploading: false,
};

describe("제작 요약", () => {
  it("브랜드·제품·말투와 추천 장수를 요약한다", () => {
    expect(createSummary(input)).toMatchObject({ brand: "브랜드", products: "제품 (1개)", cards: "추천", look: "자동 · 친근함 · 존댓말 · 색 자동", disabled: false, label: "광고 만들기 · 제품 1개" });
  });
  it("준비 안내를 기존 순서대로 고르고 자료·업로드로 제작을 막고 빈 대상은 누구나로 요약한다", () => {
    expect(createSummary({ ...input, productNames: [], genre: null, ready: false }).problem).toBe("제품을 골라 주세요");
    expect(createSummary({ ...input, genre: null, ready: false }).problem).toBe("장르를 골라 주세요");
    expect(createSummary({ ...input, ready: false, creativeProblem: "후기 확인" }).problem).toBe("제품별 특징과 근거를 남겨주세요");
    expect(createSummary({ ...input, creativeProblem: "후기 확인", templateProblem: "사진 부족" }).problem).toBe("후기 확인");
    expect(createSummary({ ...input, templateProblem: "사진 부족" }).label).toBe("사진 부족");
    expect(createSummary({ ...input, target: " " })).toMatchObject({ disabled: false, problem: null, target: "누구나" });
    expect(createSummary(input).target).toBe("직장인");
    expect(createSummary({ ...input, uploading: true }).disabled).toBe(true);
  });
  it("주제와 선택적 관련 제품을 요약하고 주제·자료 누락을 안내한다", () => {
    const topic = { ...input, mode: "TOPIC" as const, productNames: [], topic: "조명 고르기", content: "자료", photoCount: 0 };
    expect(createSummary(topic)).toMatchObject({ topic: "조명 고르기", products: "관련 제품 없음", disabled: false, photoNotice: true, label: "주제 정보글 만들기" });
    expect(createSummary({ ...topic, topic: " " }).problem).toBe("주제를 적어 주세요");
    expect(createSummary({ ...topic, content: " " }).problem).toBe("내용과 참고 자료를 적어 주세요");
  });
  it("혼합형은 실제 흐름 장수, 사진만은 사진 수 상한, 직접 선택은 최소 장수를 따른다", () => {
    expect(createSummary({ ...input, template: "MIXED" }).cards).toBe("추천 · 5장");
    expect(createSummary({ ...input, template: "MIXED", count: 4, mixedCount: 4 }).cards).toBe("4장");
    expect(createSummary({ ...input, template: "PHOTO_ONLY", photoCount: 12 }).cards).toBe("10장");
    expect(createSummary({ ...input, template: "PHOTO_ONLY", photoCount: 1 }).cards).toBe("사진 2장 이상 필요");
    expect(createSummary({ ...input, template: "INFO", count: 3 }).cards).toBe("4장");
    expect(createSummary({ ...input, productNames: ["첫째", "둘째"], count: 3 }).products).toBe("첫째, 둘째 (2개)");
  });
});
