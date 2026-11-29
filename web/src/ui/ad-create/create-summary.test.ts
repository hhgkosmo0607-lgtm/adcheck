import { describe, expect, it } from "vitest";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { CreateSummary } from "./create-summary";
import { createSummary } from "../../domain/ad-create/summary";
import { defaultLook } from "../../domain/ad-create/look";

const summary = createSummary({ brandName: "브랜드", productNames: ["머그"], mode: "PRODUCTS", topic: "", content: "",
  genre: "GOODS", template: "MIXED", count: null, mixedCount: 5, photoCount: 0, look: defaultLook(undefined),
  ready: true, creativeProblem: null, templateProblem: null, target: " ", uploading: false });

describe("반응형 제작 요약", () => {
  it("lg 기준으로 요약과 고정 막대 중 한쪽의 버튼만 표시한다", () => {
    const html = renderToStaticMarkup(createElement(CreateSummary, { summary, genreLabel: "생활용품", error: null, making: false, onMake: () => {}, autoPublishUsername: "adcheck" }));
    const [desktop, mobile] = html.split("</aside>");
    expect(desktop).toContain('class="hidden min-w-0 lg:sticky lg:top-20 lg:block lg:self-start"');
    expect(mobile).toContain("lg:hidden");
    expect(desktop.match(/<button/g)).toHaveLength(1);
    expect(mobile.match(/<button/g)).toHaveLength(1);
    for (const section of [desktop, mobile]) {
      expect(section).toContain("광고 만들기 · 제품 1개");
      expect(section).toContain("사진이 없으면 글 카드만 나와요");
      expect(section).toContain("완성되면 @adcheck에 자동으로 올라가요");
    }
    for (const value of ["머그 (1개)", "생활용품", "혼합형", "추천 · 5장", "대상", "누구나"]) expect(desktop).toContain(value);
  });
  it("준비 안 된 상태와 제작 중 상태를 두 자리에서 똑같이 막는다", () => {
    for (const props of [{ summary: { ...summary, disabled: true, label: "제품을 골라 주세요" }, making: false }, { summary, making: true }]) {
      const html = renderToStaticMarkup(createElement(CreateSummary, { ...props, genreLabel: "생활용품", error: null, onMake: () => {} }));
      expect(html.match(/<button[^>]*disabled=""/g)).toHaveLength(2);
      expect(html.match(/고른 구성과 배치로 만들어요/g)).toHaveLength(2);
    }
  });
});
