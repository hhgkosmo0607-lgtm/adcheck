import { describe, expect, it } from "vitest";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { StylePicker } from "./style-picker";
import { CARD_STYLES, defaultLook, rememberedStyle } from "../../domain/ad-create/look";
import { buildAdRequest } from "../../domain/ad-create/request";
import { defaultOptions } from "../../domain/ad-create/options";

describe("분위기 선택", () => {
  it("자동·기억한 선택·모르는 예전 값을 읽는다", () => {
    expect(defaultLook(undefined).cardStyle).toBe("AUTO");
    expect(defaultLook({ design: { cardStyle: "PREMIUM" } }).cardStyle).toBe("PREMIUM");
    expect(rememberedStyle("unknown")).toBe("AUTO");
  });
  it.each(CARD_STYLES)("$label 선택값을 요청에 보낸다", ({ value }) => {
    const request = buildAdRequest({ brandId: "b", mode: "PRODUCTS", productIds: ["p"], photoIds: [],
      topic: "", content: "", goal: "PURCHASE", template: "MIXED", genre: "GOODS", text: "", count: null,
      target: "", look: { ...defaultLook(undefined), cardStyle: value }, options: defaultOptions(undefined) });
    expect(request.look.cardStyle).toBe(value);
  });
  it.each(CARD_STYLES)("$label 견본과 선택 상태를 표시한다", ({ value }) => {
    const html = renderToStaticMarkup(createElement(StylePicker, { value, onChange: () => {} }));
    expect(html.match(/<button/g)).toHaveLength(6);
    expect(html.match(/aria-pressed="true"/g)).toHaveLength(1);
    for (const style of CARD_STYLES) expect(html).toContain(style.label);
    expect(html).toContain("견본은 분위기를 보여주는 예시");
  });
});
