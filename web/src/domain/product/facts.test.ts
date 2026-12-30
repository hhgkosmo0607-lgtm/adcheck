import { expect, test } from "vitest";
import { clashMessage, clashesFromError, clashValue, confirmedFacts, duplicateNames, groupFacts, hasSourceDetail, keepBothRequest, mergeClashes, pendingWithoutClash, readClashes, readFact, readFacts, replacementOf, reviewFacts, sourceLabel, sourceLink, storeCounts, suggestionSource, withConfirmedFacts } from "./facts";

const raw = [
  { id: "1", code: "fact_01", content: "보온 12시간", evidence: "자체 시험" },
  { id: "2", code: "fact_02", content: "용량 500ml", status: "PENDING", source: { kind: "DOCUMENT", name: "제안서.pdf", locator: "3쪽", quote: "용량은 500ml" } },
  { id: "3", code: "fact_03", content: "용량 480ml", status: "RETIRED", replacedBy: "2", source: { kind: "PAGE", name: "https://shop.example/p/1", quote: "480ml" } },
];

test("새 칸이 없는 지금 서버의 사실은 확정·직접 입력으로 읽는다", () => {
  expect(readFact(raw[0])).toEqual({ id: "1", code: "fact_01", content: "보온 12시간", evidence: "자체 시험", status: "CONFIRMED", source: { kind: "MANUAL", name: null, locator: null, quote: null }, replacedBy: null });
  expect(readFact({ id: "9", status: "이상한 값", source: null, evidence: " " })).toMatchObject({ status: "CONFIRMED", source: { kind: "MANUAL" }, evidence: null, content: "" });
  expect(readFacts(null)).toEqual([]);
});

test("상태별로 묶고, 글에는 확정만 들어간다", () => {
  const facts = readFacts(raw);
  const groups = groupFacts(facts);
  expect([groups.confirmed, groups.pending, groups.retired].map(g => g.map(f => f.id))).toEqual([["1"], ["2"], ["3"]]);
  expect(confirmedFacts(facts).map(f => f.code)).toEqual(["fact_01"]);
});

test("저장소 카드 숫자: 사실을 읽었으면 상태별로, 못 읽었으면 목록의 수를 확정으로", () => {
  expect(storeCounts({ factCount: 3, photoCount: 2 }, readFacts(raw))).toEqual({ confirmed: 1, pending: 1, photos: 2 });
  expect(storeCounts({ factCount: 3 }, null)).toEqual({ confirmed: 3, pending: 0, photos: 0 });
});

test("출처 라벨: 직접 입력·판매 페이지·사진·문서 이름과 위치", () => {
  const [manual, doc, page] = readFacts(raw);
  expect(sourceLabel(manual.source)).toBe("직접 입력");
  expect(sourceLabel(doc.source)).toBe("제안서.pdf · 3쪽");
  expect(sourceLabel(page.source)).toBe("판매 페이지");
  expect(sourceLabel({ kind: "PHOTO" })).toBe("사진");
  expect(sourceLabel({ kind: "DOCUMENT" })).toBe("문서");
  expect(sourceLink(page.source)).toBe("https://shop.example/p/1");
  expect(sourceLink({ kind: "PAGE", name: "javascript:alert(1)" })).toBeNull();
  expect(sourceLink(doc.source)).toBeNull();
});

test("펼칠 것(인용·근거·주소)이 없으면 출처를 누를 수 없다", () => {
  expect(hasSourceDetail(readFact({ id: "x", content: "가볍다" }))).toBe(false);
  expect(hasSourceDetail(readFact(raw[0]))).toBe(true);
  expect(hasSourceDetail(readFact(raw[1]))).toBe(true);
});

test("이전 값은 대신한 사실을 찾는다", () => {
  const facts = readFacts(raw);
  expect(replacementOf(facts[2], facts)?.id).toBe("2");
  expect(replacementOf(facts[0], facts)).toBeNull();
  expect(replacementOf({ replacedBy: "없음" }, facts)).toBeNull();
});

test("값이 다른 짝: 목록과 409 본문에서 읽고, 같은 짝은 한 번만", () => {
  const clash = { pending: raw[1], current: raw[0], unit: "ml", pendingValue: "500", currentValue: "480ml" };
  const list = readClashes([clash, { pending: raw[1] }, null]);
  expect(list).toHaveLength(1);
  expect(list[0].pending.status).toBe("PENDING");
  expect(clashesFromError({ detail: "값이 달라요", clashes: [clash] })).toHaveLength(1);
  expect(clashesFromError({ detail: "다른 오류" })).toEqual([]);
  expect(clashesFromError(undefined)).toEqual([]);
  expect(mergeClashes(list, readClashes([clash]))).toHaveLength(1);
  expect(pendingWithoutClash(readFacts(raw).filter(f => f.id === "2"), list)).toEqual([]);
});

test("비교 값에는 단위를 한 번만 붙인다", () => {
  expect(clashValue("500", "ml")).toBe("500ml");
  expect(clashValue("480ml", "ml")).toBe("480ml");
  expect(clashValue("12", null)).toBe("12");
  expect(clashValue(null, "ml")).toBeNull();
});

test("확정 사실만 쓰는 화면에는 확정 대기·이전 값을 넘기지 않는다", () => {
  expect(withConfirmedFacts({ product: { name: "텀블러" }, facts: raw }).facts.map(f => f.code)).toEqual(["fact_01"]);
  expect(withConfirmedFacts({ facts: null }).facts).toEqual([]);
});

test("판매 페이지·사진 후보는 출처와 인용을 함께 보낸다", () => {
  expect(suggestionSource({ source: "PAGE", quote: " 보온 12시간 유지 " })).toEqual({ kind: "PAGE", quote: "보온 12시간 유지" });
  expect(suggestionSource({ source: "PHOTO" })).toEqual({ kind: "PHOTO", quote: undefined });
  expect(suggestionSource({ source: "DOCUMENT", quote: "x" })).toBeUndefined();
  expect(suggestionSource({})).toBeUndefined();
});

test("이름이 같은 제품을 찾는다 (띄어쓰기·기호 무시)", () => {
  expect(duplicateNames(["데일리 크로스백", "미니 토트백", "데일리크로스백", "[데일리] 크로스백"])).toEqual(["데일리 크로스백"]);
  expect(duplicateNames(["가", "나", ""])).toEqual([]);
});

test("비교 중인 새 무게는 일반 확정에서 빼고 중복 안내도 남긴다", () => {
  const facts = readFacts([
    { id: "old", content: "가방 무게는 350g입니다." },
    { id: "new", status: "PENDING", content: "데일리 크로스백의 무게는 400g이다" },
    { id: "copy", status: "PENDING", content: "무게 400 g" },
  ]);
  const review = {
    conflicts: [{ factId: "new", currentId: "old", value: "400g", currentValue: "350g", unit: "g" }],
    matchesPending: ["new", "copy"],
  };
  const { clashes, duplicates, warnings } = reviewFacts(facts, review);
  expect(clashes).toHaveLength(1);
  expect(clashMessage(clashes[0])).toBe("이미 확정한 사실과 값이 달라요: 350g ↔ 400g");
  expect(keepBothRequest(clashes[0])).toEqual({ factId: "new", keepBoth: true });
  expect(pendingWithoutClash(groupFacts(facts).pending, clashes)).toEqual([facts[2]]);
  expect(duplicates.get("new")).toBe("같은 내용이 또 있어요");
  expect(duplicates.get("copy")).toBe("같은 내용이 또 있어요");
  expect(warnings.size).toBe(0);
  expect(reviewFacts(facts, review, clashes).clashes).toHaveLength(1);
  expect(reviewFacts(facts, undefined, clashes).clashes).toEqual(clashes);
});

test("둘 다 확정한 뒤 두 행에 안내만 남기고, 같은 확정 사실이 있으면 대기 중복보다 먼저 알린다", () => {
  const facts = readFacts([{ id: "a" }, { id: "b" }, { id: "c", status: "PENDING" }, { id: "d", status: "RETIRED" }]);
  const pair = { factId: "a", currentId: "b", value: "1.2L", currentValue: "800ml", unit: "ml" };
  const result = reviewFacts(facts, {
    conflicts: [pair, { ...pair, factId: "d" }, { ...pair, currentId: "missing" }],
    matchesPending: ["c"], matchesConfirmed: ["c"],
  });
  expect(result.warnings.size).toBe(2);
  expect(result.warnings.get("a")).toBe("값이 다른 확정 사실이 있어요: 1.2L ↔ 800ml");
  expect(result.warnings.get("b")).toBe(result.warnings.get("a"));
  expect(result.duplicates.get("c")).toBe("이미 확정한 사실과 같아요");
  expect(result.clashes).toEqual([]);
  expect(reviewFacts(facts).warnings.size).toBe(0);
});

test("같은 새 값이 확정 여러 건과 다를 때 한 건만 교체하지 않도록 구분한다", () => {
  const facts = readFacts([{ id: "a" }, { id: "b" }, { id: "c", status: "PENDING" }]);
  const conflicts = ["a", "b"].map(currentId => ({ factId: "c", currentId }));
  expect(reviewFacts(facts, { conflicts }).multiple.has("c")).toBe(true);
  expect(reviewFacts(facts, { conflicts: [conflicts[0]] }).multiple.size).toBe(0);
});
