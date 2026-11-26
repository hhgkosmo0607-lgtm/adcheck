import { describe, expect, it } from "vitest";
import { MIXED_PHOTO_CARD_MIN_PHOTOS, extrasError, mixedFlow, type AdExtras } from "./mixed-flow";
import { GENRE_TEMPLATE, usableTemplate } from "./composition";
import { buildAdRequest } from "./request";
import { defaultLook } from "./look";
import { defaultOptions } from "./options";

const products = [{ id: "p", name: "제품", facts: [] }];
const review = { productId: "p", quote: "편해요", sourceUrl: "https://example.invalid/review", approved: true };
const offer = { productId: "p", regularPrice: 20000, salePrice: 10000, startsOn: "2099-01-01", endsOn: "2099-01-31", conditions: "조건 없음", sourceUrl: "https://example.invalid/offer", salesUrl: "https://example.invalid/buy", confirmed: true };

describe("혼합형 흐름", () => {
  it("사진 카드 기준은 서버와 같은 3장", () => {
    expect(MIXED_PHOTO_CARD_MIN_PHOTOS).toBe(3);
  });
  it("실제 순서와 자료 추가 안내를 나누고 특징은 장마다 표시한다", () => {
    const flow = mixedFlow(3, true, false, {}, 0);
    expect(flow.order.map(c => c.label)).toEqual(["표지", "특징", "특징", "생활 장면", "특징", "구매 안내"]);
    expect(flow.addable.map(c => c.label)).toEqual(["사진", "상세 정보", "후기", "혜택"]);
    expect(flow.trimmed).toEqual([]);
    expect(mixedFlow(3, true, false, { offer }, 0).order.at(-1)?.label).toBe("혜택");
    expect(mixedFlow(3, true, false, { offer }, 0).addable.map(c => c.role)).not.toContain("TERMS");
  });
  it("자료가 있는 카드를 장수 때문에 빼도 추가 자료 안내에 섞지 않는다", () => {
    const flow = mixedFlow(3, true, true, { review, offer }, 0, 4);
    expect(flow.order.map(c => c.role)).toEqual(["COVER", "BENEFIT", "QUOTE", "TERMS"]);
    expect(flow.trimmed.map(c => c.label)).toEqual(["특징", "특징", "생활 장면", "상세 정보"]);
    expect(flow.addable.map(c => c.role)).toEqual(["PHOTO"]);
    expect(mixedFlow(1, false, false, {}, 0, 3).addable.map(c => c.role)).toEqual(["BENEFIT", "PHOTO", "SCENE", "SPEC", "QUOTE", "TERMS"]);
  });
  for (const facts of [1, 3, 5]) for (const scene of [false, true]) for (const hasReview of [false, true]) for (const hasOffer of [false, true]) {
    it(`특징 ${facts}, 장면 ${scene}, 후기 ${hasReview}, 혜택 ${hasOffer}`, () => {
      const extras = { review: hasReview ? review : undefined, offer: hasOffer ? offer : undefined };
      const flow = mixedFlow(facts, scene, false, extras, 0);
      expect(flow.count).toBe(2 + Math.min(3, facts) + Number(scene) + Number(hasReview));
      expect(flow.cards.filter(c => c.count).map(c => c.role)).toEqual(["COVER", "BENEFIT", ...(scene ? ["SCENE"] : []), ...(hasReview ? ["QUOTE"] : []), hasOffer ? "TERMS" : "CTA"]);
    });
  }
  for (const scene of [false, true]) for (const specs of [false, true]) {
    it(`상세 정보 ${specs}, 장면 ${scene}: 서버와 같은 순서·장수`, () => {
      const flow = mixedFlow(2, scene, specs, {}, 0);
      expect(flow.count).toBe(2 + 2 + Number(scene) + Number(specs));
      expect(flow.cards.filter(c => c.count).map(c => c.role)).toEqual(["COVER", "BENEFIT", ...(scene ? ["SCENE"] : []), ...(specs ? ["SPEC"] : []), "CTA"]);
      expect(flow.cards.find(c => c.role === "SPEC")?.reason).toBe(specs ? "입력한 상세 정보를 그대로 표로" : "상세 정보가 없어 상세 카드는 빠져요");
    });
  }
  const expected = [
    ["COVER", "BENEFIT", "TERMS"],
    ["COVER", "BENEFIT", "QUOTE", "TERMS"],
    ["COVER", "BENEFIT", "SCENE", "QUOTE", "TERMS"],
    ["COVER", "BENEFIT", "BENEFIT", "SCENE", "QUOTE", "TERMS"],
    ["COVER", "BENEFIT", "PHOTO", "BENEFIT", "SCENE", "QUOTE", "TERMS"],
    ["COVER", "BENEFIT", "PHOTO", "BENEFIT", "SCENE", "SPEC", "QUOTE", "TERMS"],
    ["COVER", "BENEFIT", "PHOTO", "BENEFIT", "SCENE", "BENEFIT", "SPEC", "QUOTE", "TERMS"],
  ];
  for (const count of [3, 4, 5, 6, 7, 8, 9]) it(`${count}장 선택은 서버와 같은 카드 순서`, () => {
    const flow = mixedFlow(3, true, true, { review, offer }, 3, count);
    expect(flow).toMatchObject({ min: 3, max: 9, count });
    expect(flow.order.map(card => card.role)).toEqual(expected[count - 3]);
    expect(flow.cards.filter(card => card.count === 0 && card.role !== "CTA").every(card => card.reason === "고른 장수에 맞춰 뺐어요")).toBe(true);
  });
  it("자료가 줄면 최대 장수로 줄이고 자동은 최대를 쓴다", () => {
    expect(mixedFlow(1, false, false, {}, 0, 8).count).toBe(3);
    expect(mixedFlow(3, true, true, { review, offer }, 0, null).count).toBe(8);
    expect(mixedFlow(3, false, false, {}, 0, 3).cards.find(card => card.role === "BENEFIT")?.count).toBe(1);
  });
  it("없는 자료와 이유를 알린다", () => {
    expect(mixedFlow(0, false, false, {}, 0).cards.filter(c => !c.count).map(c => c.role)).toEqual(["BENEFIT", "PHOTO", "SCENE", "SPEC", "QUOTE", "TERMS"]);
    expect(mixedFlow(1, false, false, {}, 0).cards.find(c => c.role === "SCENE")?.reason).toContain("사진이 없어");
  });
  it("가장 많은 구성도 10장 안 (특징 3·장면·상세·후기·혜택 = 8장)", () => {
    expect(mixedFlow(5, true, true, { review, offer }, 0).count).toBe(8);
  });
  for (const photos of [0, 1, 2, 3, 4]) it(`사진 ${photos}장 경계와 안내`, () => {
    const flow = mixedFlow(3, true, true, { review, offer }, photos);
    expect(flow.max).toBe(photos >= 3 ? 9 : 8);
    expect(flow.order.some(c => c.role === "PHOTO")).toBe(photos >= 3);
    expect(flow.addable.some(c => c.role === "PHOTO")).toBe(photos < 3);
    if (photos < 3) expect(flow.cards.find(c => c.role === "PHOTO")?.reason).toBe("사진이 3장 이상이면 글 없는 사진 카드가 들어가요");
  });
  it("혼합형은 여러 제품·주제·자동 요청에서 해제한다", () => {
    expect(GENRE_TEMPLATE.GOODS).toBe("FASHION_LOOK");
    expect(usableTemplate("MIXED", "PRODUCTS", 2, true)).toBeNull();
    expect(usableTemplate("MIXED", "TOPIC", 1, true)).toBeNull();
    expect(usableTemplate("MIXED", "PRODUCTS", 1, false)).toBeNull();
    expect(usableTemplate("MIXED", "PRODUCTS", 1, true)).toBe("MIXED");
  });
  it("후기·혜택을 함께 검증하고 기존 검사로 잘못된 자료를 거절한다", () => {
    expect(extrasError({ review, offer }, products, "2099-01-10")).toBeNull();
    for (const extras of [{ review: { ...review, approved: false } }, { review: { ...review, quote: "가".repeat(121) } }, { review: { ...review, productId: "other" } }, { offer: { ...offer, endsOn: "2020-01-01" } }, { offer: { ...offer, salePrice: 30000 } }, { offer: { ...offer, conditions: "" } }]) {
      expect(extrasError(extras, products, "2099-01-10")).toBeTruthy();
    }
  });
  it("선택 장수와 look.extras로 두 자료를 그대로 보낸다", () => {
    const extras: AdExtras = { review, offer };
    const input = { brandId: "b", mode: "PRODUCTS" as const, topic: "", content: "", productIds: ["p"], photoIds: [], goal: "PURCHASE" as const, genre: "GOODS" as const, template: "MIXED" as const, text: "", count: 5, target: "직장인", look: defaultLook(undefined), options: defaultOptions(undefined), extras };
    const body = JSON.parse(JSON.stringify(buildAdRequest(input)));
    expect(body.look.extras).toEqual(extras);
    expect(body.look).not.toHaveProperty("creativeChoice");
    expect(body.cardCount).toBe(5);
    expect(buildAdRequest({ ...input, count: null }).cardCount).toBeUndefined();
    expect(JSON.parse(JSON.stringify(buildAdRequest({ ...input, template: "INFO" })) ).look).not.toHaveProperty("extras");
  });
});
