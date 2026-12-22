import { expect, test } from "vitest";
import { adHref, wantsDetail, readFactCodes, composeProblem, keepComposition, restoreComposition, compositionSummary, makeHref, pageOutputs, pageRequests, readResult, removeId, replaceId, resultHref, selectedCategory, startComposition, stepLinks, toggle, wantsAd } from "./make";

const codes = ["fact_01", "fact_02", "fact_03"];
const start = startComposition(codes, ["부가세 별도", "개인차가 있을 수 있어요"]);

test("처음에는 사실·고지가 모두 체크되어 있고 결과물은 고르지 않았다", () => {
  expect(start).toMatchObject({ outputs: [], factCodes: codes, notices: ["부가세 별도", "개인차가 있을 수 있어요"], includePrice: true });
  expect(composeProblem(start)).toContain("결과물");
  expect(composeProblem({ outputs: ["BLOG"], factCodes: [] })).toContain("사실");
  expect(composeProblem({ outputs: ["BLOG"], factCodes: ["fact_01"] })).toBeNull();
});

test("체크를 켜고 꺼도 기준 목록의 순서를 지킨다", () => {
  expect(toggle(["fact_03"], "fact_01", codes)).toEqual(["fact_01", "fact_03"]);
  expect(toggle(codes, "fact_02", codes)).toEqual(["fact_01", "fact_03"]);
});

test("블로그·상세는 종류마다 요청 하나, 인스타 광고는 요청하지 않고 따로 넘긴다", () => {
  const c = { ...start, outputs: ["DETAIL", "INSTAGRAM", "BLOG"] as const, mustInclude: " 3월 말까지 무료 배송 ", tone: "" };
  const requests = pageRequests({ ...c, outputs: [...c.outputs] }, codes);
  expect(requests).toEqual([
    { kind: "BLOG", includePrice: true, mustInclude: "3월 말까지 무료 배송", notices: ["부가세 별도", "개인차가 있을 수 있어요"] },
    { kind: "DETAIL", includePrice: true, mustInclude: "3월 말까지 무료 배송", notices: ["부가세 별도", "개인차가 있을 수 있어요"], category: "GENERAL" },
  ]);
  expect(wantsAd(c.outputs)).toBe(true);
  expect(pageOutputs(["INSTAGRAM"])).toEqual([]);
  expect(pageRequests({ ...start, outputs: ["INSTAGRAM"] }, codes)).toEqual([]);
});

test("사실을 일부만 골랐으면 그 번호만, 모두 골랐으면 칸을 빼고 보낸다. 고지를 다 끄면 칸을 뺀다", () => {
  const some = pageRequests({ ...start, outputs: ["BLOG"], factCodes: ["fact_03", "fact_01", "없는 번호"], notices: [], includePrice: false, tone: " 편하게 " }, codes);
  expect(some).toEqual([{ kind: "BLOG", includePrice: false, tone: "편하게", factCodes: ["fact_01", "fact_03"] }]);
  expect(pageRequests({ ...start, outputs: ["BLOG"] }, codes)[0]).not.toHaveProperty("factCodes");
});

test("요약은 고른 수와 결과물 이름", () => {
  expect(compositionSummary({ ...start, outputs: ["BLOG", "INSTAGRAM"], factCodes: ["fact_01"] })).toEqual({ facts: 1, outputs: 2, notices: 2, labels: ["인스타 광고", "블로그 글"] });
});

test("단계 표시는 앞 단계로만 돌아갈 수 있다", () => {
  expect(stepLinks(1).map(s => [s.state, s.href])).toEqual([["now", null], ["later", null], ["later", null]]);
  expect(stepLinks(2, "p 1").map(s => [s.state, s.href])).toEqual([["done", "/make"], ["now", null], ["later", null]]);
  expect(stepLinks(3, "p1").map(s => s.href)).toEqual(["/make", "/make?product=p1", null]);
  expect(stepLinks(3, null).map(s => s.href)).toEqual(["/make", null, null]);
  expect(makeHref("p 1")).toBe("/make?product=p%201");
  expect(adHref("p1")).toBe("/new?product=p1");
  expect(adHref("p1", ["fact_01", "fact_03"])).toBe("/new?product=p1&facts=fact_01,fact_03");
  expect(readFactCodes("fact_01, fact_03,,fact_01")).toEqual(["fact_01", "fact_03"]);
  expect(readFactCodes(null)).toEqual([]);
});

test("결과 주소에 만든 글의 id를 담고 그대로 읽는다", () => {
  const result = { productId: "p1", ids: ["a", "b"], ad: true, failed: [], facts: ["fact_02"] };
  const href = resultHref(result);
  expect(href).toBe("/make/result?product=p1&ids=a,b&ad=1&facts=fact_02");
  const params = new URLSearchParams(href.split("?")[1]);
  expect(readResult(name => params.get(name))).toEqual(result);
  expect(readResult(() => null)).toEqual({ productId: null, ids: [], ad: false, failed: [], facts: [] });
  const odd = new URLSearchParams("ids=a,,a,b&failed=DETAIL,INSTAGRAM,기타");
  expect(readResult(name => odd.get(name))).toMatchObject({ ids: ["a", "b"], failed: ["DETAIL"] });
  expect(resultHref({ productId: "p1", ids: [], ad: false, failed: ["BLOG"], facts: ["fact_01"] })).toBe("/make/result?product=p1&failed=BLOG");
});

test("다시 만든 글은 같은 탭 자리에, 지운 글은 탭에서 뺀다", () => {
  const result = { productId: "p1", ids: ["a", "b"], ad: false, failed: [], facts: [] };
  expect(replaceId(result, "a", "c").ids).toEqual(["c", "b"]);
  expect(removeId(result, "a").ids).toEqual(["b"]);
});

test("적던 내용 구성을 되살린다: 없어진 것은 빼고, 그 뒤 생긴 사실·고지는 체크한다", () => {
  const edited = { ...start, outputs: ["BLOG" as const], factCodes: ["fact_01"], notices: [], mustInclude: "무료 배송", includePrice: false, tone: "편하게" };
  const kept = keepComposition(edited, codes, ["부가세 별도", "개인차가 있을 수 있어요"]);
  // 그대로 돌아오면 그대로
  expect(restoreComposition(kept, codes, ["부가세 별도", "개인차가 있을 수 있어요"])).toEqual(edited);
  // fact_01이 지워지고 fact_04·새 고지가 생겼다
  expect(restoreComposition(kept, ["fact_02", "fact_04"], ["부가세 별도", "교환은 7일 안에"])).toMatchObject({
    outputs: ["BLOG"], factCodes: ["fact_04"], notices: ["교환은 7일 안에"], mustInclude: "무료 배송", includePrice: false, tone: "편하게",
  });
});

test("읽을 수 없는 기억은 버린다", () => {
  expect(restoreComposition(null, codes, [])).toBeNull();
  expect(restoreComposition("{깨진 글", codes, [])).toBeNull();
  expect(restoreComposition("{}", codes, [])).toBeNull();
  expect(restoreComposition(JSON.stringify({ c: { outputs: ["없는종류", 3], factCodes: "x" } }), codes, [])).toMatchObject({ outputs: [], factCodes: codes, mustInclude: "", includePrice: true });
});

test("상세페이지 구성: 서버가 추천한 값으로 시작하고(없으면 일반), 상세페이지 요청에만 싣는다", () => {
  expect(startComposition(codes, []).category).toBe("GENERAL");
  expect(startComposition(codes, [], undefined).category).toBe("GENERAL");
  const beauty = startComposition(codes, [], "COSMETICS");
  const requests = pageRequests({ ...beauty, outputs: ["BLOG", "DETAIL"] }, codes);
  expect(requests[0]).not.toHaveProperty("category");
  expect(requests[1]).toMatchObject({ kind: "DETAIL", category: "COSMETICS" });
  expect(wantsDetail(["DETAIL"])).toBe(true);
  expect(wantsDetail(["BLOG"])).toBe(false);
  // 기억해 둔 구성을 되살리고, 없거나 모르는 값이면 넘겨받은 처음 값
  const kept = keepComposition({ ...beauty, category: "CLOTHING" }, codes, []);
  expect(restoreComposition(kept, codes, [], "COSMETICS")?.category).toBe("CLOTHING");
  const food = { ...startComposition(codes, [], "FOOD"), outputs: ["DETAIL" as const] };
  expect(selectedCategory(food, "FOOD")).toBe(true);
  expect(selectedCategory(food, "GENERAL")).toBe(false);
  expect(restoreComposition(keepComposition(food, codes, []), codes, [], "COSMETICS")).toEqual(food);
  expect(pageRequests(food, codes)[0]).toMatchObject({ kind: "DETAIL", category: "FOOD" });
  expect(restoreComposition(JSON.stringify({ c: { category: "UNKNOWN" } }), codes, [], "COSMETICS")?.category).toBe("COSMETICS");
});
