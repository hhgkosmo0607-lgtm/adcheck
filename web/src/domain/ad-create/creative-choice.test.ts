import { describe, expect, it } from "vitest";
import { chooseCreative, creativeError, evidenceError } from "./creative-choice";
import { buildAdRequest } from "./request";
import { defaultLook } from "./look";
import { defaultOptions } from "./options";

describe("광고 예시 선택", () => {
  it("좋은 특징과 사진을 확인하고, 생활 장면형은 실제 사용 사진을 요구한다", () => {
    expect(creativeError(null, 0)).toBeNull();
    const picked = chooseCreative("LIFESTYLE");
    expect(creativeError(picked, 1, 1)).toContain("특징");
    picked.preferences = ["BIG_PHOTO"];
    expect(creativeError(picked, 1, 0)).toContain("생활 장면");
    expect(creativeError(picked, 1, 1)).toBeNull();
  });
  it("제품 순서·본문·기존 구성을 유지하면서 버전과 선택값을 보낸다", () => {
    const creativeChoice = { ...chooseCreative("FEATURE"), preferences: ["SHORT_COPY" as const] };
    const body = buildAdRequest({ brandId: "b", mode: "PRODUCTS", productIds: ["p2", "p1"], photoIds: [], topic: "", content: "", goal: "PURCHASE", template: "INFO", genre: "GOODS", text: "추가 요청", count: 6, target: "직장인", look: defaultLook(undefined), options: defaultOptions(undefined), creativeChoice });
    expect(body.look.creativeChoice).toEqual(creativeChoice);
    expect(body.look.creativeChoice?.version).toBe("choice-v2");
    expect(body.subject.productIds).toEqual(["p2", "p1"]);
    expect(body.template).toBe("INFO"); expect(body.text).toBe("추가 요청");
  });
});

const evidenceProducts = [{ id: "one", name: "첫 제품", facts: [{ code: "fact_01", content: "무게 280g", evidence: "실측" }] }, { id: "two", name: "둘째 제품", facts: [{ code: "fact_01", content: "무게 300g", evidence: "실측" }] }];
it("비교 자료는 제품별 사실 번호와 현재 순서·기준일을 확인한다", () => {
  const c = { ...chooseCreative("COMPARISON"), evidence: { comparison: { criterion: "무게", unit: "g", checkedOn: "2026-10-19", confirmed: true, items: [{ productId: "one", factId: "p1_fact_01" }, { productId: "two", factId: "p2_fact_01" }] } } };
  expect(evidenceError(c, evidenceProducts, "PRODUCTS", "2026-10-19")).toBeNull();
  expect(evidenceError(c, [...evidenceProducts].reverse(), "PRODUCTS", "2026-10-19")).toContain("순서");
  expect(evidenceError(c, evidenceProducts, "PRODUCTS", "2026-10-18")).toContain("기준일");
  expect(evidenceError(c, evidenceProducts, "TOPIC", "2026-10-19")).toContain("제품 소개");
});
it("후기는 실제 원문·http 출처·사용 확인과 한 제품이 필요하다", () => {
  const c = { ...chooseCreative("REVIEW"), evidence: { review: { productId: "one", quote: "손잡이가 편했어요", sourceUrl: "https://example.com/review", approved: true } } };
  expect(evidenceError(c, evidenceProducts.slice(0, 1), "PRODUCTS", "2026-10-19")).toBeNull();
  expect(evidenceError(c, evidenceProducts, "PRODUCTS", "2026-10-19")).toContain("하나");
  c.evidence.review.approved = false;
  expect(evidenceError(c, evidenceProducts.slice(0, 1), "PRODUCTS", "2026-10-19")).toContain("확인");
  c.evidence.review.approved = true; c.evidence.review.sourceUrl = "javascript:alert(1)";
  expect(evidenceError(c, evidenceProducts.slice(0, 1), "PRODUCTS", "2026-10-19")).toContain("출처");
});
it("혜택은 정수 원화·정확한 기간·조건·출처·구매 링크를 요구한다", () => {
  const c = { ...chooseCreative("OFFER"), evidence: { offer: { productId: "one", regularPrice: 30000, salePrice: 20000, startsOn: "2026-10-19", endsOn: "2026-10-20", conditions: "회원 쿠폰 적용", sourceUrl: "https://example.com/event", salesUrl: "https://example.com/buy", confirmed: true } } };
  const check = () => evidenceError(c, evidenceProducts.slice(0, 1), "PRODUCTS", "2026-10-19");
  expect(check()).toBeNull();
  c.evidence.offer.salePrice = 30000; expect(check()).toContain("혜택가");
  c.evidence.offer.salePrice = 12.5; expect(check()).toContain("혜택가");
  c.evidence.offer.salePrice = 20000; c.evidence.offer.endsOn = "2026-02-30"; expect(check()).toContain("기간");
  c.evidence.offer.endsOn = "2026-10-20"; c.evidence.offer.conditions = " "; expect(check()).toContain("조건");
});

it("후기 원문은 카드에 실을 수 있는 120자까지 받는다", () => {
  const c = { ...chooseCreative("REVIEW"), evidence: { review: { productId: "one", quote: "가".repeat(120), sourceUrl: "https://example.com/review", approved: true } } };
  expect(evidenceError(c, evidenceProducts.slice(0, 1), "PRODUCTS", "2026-10-19")).toBeNull();
  for (const length of [121, 300]) {
    c.evidence.review.quote = "가".repeat(length);
    expect(evidenceError(c, evidenceProducts.slice(0, 1), "PRODUCTS", "2026-10-19")).toContain("120자");
  }
});


it("비교 카드의 기준 30자·단위 20자 경계를 검사한다", () => {
  const c = { ...chooseCreative("COMPARISON"), evidence: { comparison: { criterion: "가".repeat(30), unit: "나".repeat(20), checkedOn: "2026-10-19", confirmed: true, items: [{ productId: "one", factId: "p1_fact_01" }, { productId: "two", factId: "p2_fact_01" }] } } };
  const check = () => evidenceError(c, evidenceProducts, "PRODUCTS", "2026-10-19");
  expect(check()).toBeNull();
  for (const [criterion, unit] of [[31, 20], [30, 21], [80, 40]]) {
    c.evidence.comparison.criterion = "가".repeat(criterion);
    c.evidence.comparison.unit = "나".repeat(unit);
    expect(check()).toBe("카드에 싣는 비교 기준은 30자, 단위는 20자까지예요");
  }
});

it("빈 대상도 제품 하나·여러 제품·주제 요청에 빈 문자열로 보낸다", () => {
  for (const mode of ["PRODUCTS", "TOPIC"] as const) for (const productIds of [["p1"], ["p1", "p2"], []]) {
    const input = { brandId: "b", mode, productIds, photoIds: [], topic: "주제", content: "자료", goal: "PURCHASE" as const,
      template: "INFO" as const, genre: "GOODS" as const, text: "", count: null, target: " ", look: defaultLook(undefined), options: defaultOptions(undefined) };
    expect(JSON.parse(JSON.stringify(buildAdRequest(input))).target).toBe("");
    expect(buildAdRequest({ ...input, target: " 직장인 " }).target).toBe("직장인");
  }
});
