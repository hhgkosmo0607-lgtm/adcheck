import { describe, expect, it } from "vitest";
import { GENRE_TEMPLATE, captionsPhotos, compositionProblem, isPhotoOnly, minimumCards, photoOnlyAllowed, photoOnlyCards, resolveTemplate, usableTemplate } from "./composition";
import { defaultGenre } from "./default-genre";
import { defaultLook, lookSummary, validColor } from "./look";
import { defaultOptions, optionsBody, optionsSummary } from "./options";
import { buildAdRequest } from "./request";
import type { AdMode, Genre, Template } from "./types";

const request = (patch: Partial<Parameters<typeof buildAdRequest>[0]> = {}) => buildAdRequest({
  brandId: "brand1", mode: "PRODUCTS", productIds: ["p1"], photoIds: ["photo1"],
  topic: " 조명 고르는 법 ", content: " 각도 조절 확인 ", keyFact: "fact_01",
  goal: "PURCHASE", template: "PRODUCT_INTRO", genre: "GOODS", text: " 차분하게 ",
  count: 3, target: " 바쁜 직장인 ", look: defaultLook(undefined), options: defaultOptions(undefined), ...patch,
});
// JSON에서 undefined가 빠지는 실제 전송 모양을 확인한다.
const json = (value: unknown) => JSON.parse(JSON.stringify(value));

describe("사진만 구성", () => {
  it("제품 하나·직접 구성일 때만 쓸 수 있다 (서버 규칙과 같음)", () => {
    expect(photoOnlyAllowed("PRODUCTS", 1, true)).toBe(true);
    expect(photoOnlyAllowed("PRODUCTS", 0, true)).toBe(true);
    expect(photoOnlyAllowed("PRODUCTS", 2, true)).toBe(false);
    expect(photoOnlyAllowed("TOPIC", 0, true)).toBe(false);
    expect(photoOnlyAllowed("PRODUCTS", 1, false)).toBe(false);
  });
  it("못 쓰게 되면 고른 구성을 해제한다", () => {
    expect(usableTemplate("PHOTO_ONLY", "PRODUCTS", 1, true)).toBe("PHOTO_ONLY");
    expect(usableTemplate("PHOTO_ONLY", "PRODUCTS", 3, true)).toBeNull();
    expect(usableTemplate("PHOTO_ONLY", "TOPIC", 0, true)).toBeNull();
    expect(usableTemplate("PHOTO_ONLY", "PRODUCTS", 1, false)).toBeNull();
    expect(usableTemplate("FASHION_LOOK", "PRODUCTS", 3, false)).toBe("FASHION_LOOK");
    expect(usableTemplate(null, "PRODUCTS", 1, true)).toBeNull();
  });
  it("장수는 사진 수, 2~10장", () => {
    expect([0, 1, 2, 7, 10, 12].map(photoOnlyCards)).toEqual([null, null, 2, 7, 10, 10]);
    expect(minimumCards("PHOTO_ONLY", "PRODUCTS", 1)).toBe(2);
  });
  it("사진이 2장 미만이면 만들기를 막는다", () => {
    expect(compositionProblem("PHOTO_ONLY", 1)).toBe("사진만 구성은 사진이 2장 이상 필요해요");
    expect(compositionProblem("PHOTO_ONLY", 2)).toBeNull();
    expect(compositionProblem("PRODUCT_INTRO", 0)).toBeNull();
  });
  it("장르를 바꿔도 사진만은 그대로", () => {
    expect(resolveTemplate("PHOTO_ONLY", "APP")).toBe("PHOTO_ONLY");
    expect(isPhotoOnly("PHOTO_ONLY")).toBe(true);
    expect(isPhotoOnly("INFO")).toBe(false);
  });
});

describe("광고 구성과 장르", () => {
  it.each<[Template, Genre | null, Template]>([
    ["PRODUCT_INTRO", "APP", "APP_SHOWCASE"], ["APP_SHOWCASE", "GOODS", "PRODUCT_INTRO"],
    ["PRODUCT_INTRO", null, "PRODUCT_INTRO"], ["INFO", "APP", "INFO"], ["FASHION_LOOK", "APP", "FASHION_LOOK"],
  ])("소개형 전환 %s / %s → %s", (template, genre, expected) => expect(resolveTemplate(template, genre)).toBe(expected));
  it("새 광고는 룩북형, 앱은 서비스 소개형으로 시작한다", () => {
    expect(GENRE_TEMPLATE).toEqual({ GOODS: "FASHION_LOOK", BEAUTY: "FASHION_LOOK", FOOD: "FASHION_LOOK", FASHION: "FASHION_LOOK", APP: "APP_SHOWCASE" });
  });
  it.each<[Template, AdMode, number, number]>([
    ["PRODUCT_INTRO", "PRODUCTS", 1, 3], ["PRODUCT_INTRO", "PRODUCTS", 3, 5],
    ["PRODUCT_INTRO", "PRODUCTS", 8, 10], ["INFO", "PRODUCTS", 1, 4],
    ["INFO", "TOPIC", 0, 4], ["INFO", "TOPIC", 2, 5], ["INFO", "TOPIC", 7, 10],
  ])("최소 장수 %s / %s / %i → %i", (t, m, n, expected) => expect(minimumCards(t, m, n)).toBe(expected));
  it("식품 장르를 제품에서 읽고 제작 요청에 담는다", () => {
    expect(defaultGenre(null, "FOOD", [])).toBe("FOOD");
    expect(json(request({ genre: "FOOD" })).genre).toBe("FOOD");
  });
  it("직접 선택 → 제품 → 최근 제품 → 빈 값 순서다", () => {
    const products = [{}, { genre: "APP" }, { genre: "FASHION" }];
    expect(defaultGenre("BEAUTY", "GOODS", products)).toBe("BEAUTY");
    expect(defaultGenre(null, "GOODS", products)).toBe("GOODS");
    expect(defaultGenre(null, null, products)).toBe("APP");
    expect(defaultGenre(null, "", products)).toBe("APP");
    expect(defaultGenre(null, undefined, [{}])).toBeNull();
    expect(defaultGenre(null, null, [])).toBeNull();
  });
});

describe("요청 본문", () => {
  it("단일 제품도 brandId와 subject로 보낸다", () => {
    expect(json(request())).toEqual({
      brandId: "brand1", subject: { mode: "PRODUCTS", productIds: ["p1"], photoIds: [] },
      keyFactId: "fact_01", goal: "PURCHASE", template: "PRODUCT_INTRO", genre: "GOODS",
      text: "차분하게", cardCount: 3, target: "바쁜 직장인", tone: "친근함",
      look: { cardStyle: "AUTO", honorific: true, emoji: false, photoUse: "AUTO", textLayout: "AUTO", showPrice: true, cutout: false },
    });
  });
  it("여러 제품의 순서와 첫 제품 사실 번호를 보낸다", () => {
    const body = request({ productIds: ["p2", "p1", "p3"] });
    expect(body.subject.productIds).toEqual(["p2", "p1", "p3"]);
    expect(body.keyFactId).toBe("p1_fact_01"); expect(body.cardCount).toBe(5);
  });
  it("주제는 INFO·INTEREST와 자료를 보내며 강조 사실을 빼고 장수를 보정한다", () => {
    const body = request({ mode: "TOPIC", template: "INFO", goal: "INTEREST", productIds: ["p2", "p1"] });
    expect(body.subject).toEqual({ mode: "TOPIC", topic: "조명 고르는 법", content: "각도 조절 확인", productIds: ["p2", "p1"], photoIds: ["photo1"] });
    expect(body.template).toBe("INFO"); expect(body.goal).toBe("INTEREST");
    expect(json(body)).not.toHaveProperty("keyFactId"); expect(body.cardCount).toBe(5);
    expect(request({ mode: "TOPIC", template: "INFO", productIds: [] }).cardCount).toBe(4);
  });
  it("자동 장수·빈 추가 요청·빈 강조 사실은 보내지 않는다", () => {
    const body = json(request({ count: null, text: " ", keyFact: "" }));
    expect(body).not.toHaveProperty("cardCount"); expect(body).not.toHaveProperty("text"); expect(body).not.toHaveProperty("keyFactId");
    expect(request({ count: 8, template: "INFO" }).cardCount).toBe(8);
  });
  it("계산된 앱 소개 구성과 분리 배치를 그대로 보낸다", () => {
    const body = request({ genre: "APP", template: resolveTemplate("PRODUCT_INTRO", "APP"),
      options: { ...defaultOptions(undefined), textLayout: "SEPARATE" } });
    expect(body.template).toBe("APP_SHOWCASE"); expect(body.look.textLayout).toBe("SEPARATE");
  });
});

describe("말투와 광고 옵션", () => {
  it("기본 말투와 기억된 false 값을 유지하고 색은 자동으로 시작한다", () => {
    expect(defaultLook(undefined)).toEqual({ tone: "친근함", honorific: true, emoji: false, color: "", cardStyle: "AUTO" });
    expect(defaultLook({ tone: { personality: "차분함", honorific: false, emoji: true } })).toEqual({ tone: "차분함", honorific: false, emoji: true, color: "", cardStyle: "AUTO" });
    expect(lookSummary(defaultLook(undefined))).toBe("자동 · 친근함 · 존댓말 · 색 자동");
    expect(lookSummary({ tone: "발랄함", honorific: false, emoji: true, color: "#1F2A44" })).toBe("자동 · 발랄함 · 반말 · 이모지 · 남색");
    expect(lookSummary({ ...defaultLook(undefined), color: "#123456" })).toContain("#123456");
  });
  it("옵션 기본값과 보류한 누끼 값을 유지한다", () => {
    expect(defaultOptions(undefined)).toEqual({ photoUse: "AUTO", textLayout: "AUTO", showPrice: true, cutout: false });
    expect(defaultOptions({ design: { photoUse: "ALL", textLayout: "OVERLAY", showPrice: false } })).toEqual({ photoUse: "ALL", textLayout: "OVERLAY", showPrice: false, cutout: false });
  });
  it("기본값과 다른 옵션만 요약하고 본문에는 모든 값을 넣는다", () => {
    expect(optionsSummary(defaultOptions(undefined))).toBe("기본");
    const options = { photoUse: "ALL", textLayout: "OVERLAY", showPrice: false, cutout: false } as const;
    expect(optionsSummary(options)).toBe("사진 전부 · 사진 위에 글 · 가격 빼기");
    expect(optionsSummary({ ...options, textLayout: "SEPARATE" })).toBe("사진 전부 · 사진·글 따로 · 가격 빼기");
    expect(optionsBody(options)).toEqual(options);
  });
  it.each(["", "#1F2A44", "#abcdef"])("색 코드 허용: %s", c => expect(validColor(c)).toBe(true));
  it.each(["#fff", "123456", "#GG1234", " #123456", "#12345678"])("색 코드 거절: %s", c => expect(validColor(c)).toBe(false));
});

describe("룩북형 사진 카드", () => {
  it("룩북형만 색 띠·글 칸 없이 사진 위에 글을 얹는다", () => {
    expect(captionsPhotos("FASHION_LOOK")).toBe(true);
    for (const t of ["PRODUCT_INTRO", "APP_SHOWCASE", "INFO", "MIXED", "PHOTO_ONLY"] as const) expect(captionsPhotos(t)).toBe(false);
  });
});
