import { describe, expect, it } from "vitest";
import { addSpecLine, cleanSpecs, pickError, recommendedIndexes, removeSpecLine, sameSpecs, SPEC_LIMITS, specCandidatesOf, specLinesOf, specsError, updateSpecLine } from "./specs";

describe("제품 상세 정보", () => {
  it("서버 응답의 빈 필드는 빈 글자로 읽는다", () => {
    expect(specLinesOf(undefined)).toEqual([]);
    expect(specLinesOf([{ label: "용량" }])).toEqual([{ label: "용량", value: "" }]);
  });
  it("빈 줄은 빼고 앞뒤 빈칸을 지운다", () => {
    expect(cleanSpecs([{ label: " 용량 ", value: "350ml " }, { label: "", value: " " }])).toEqual([{ label: "용량", value: "350ml" }]);
    expect(specsError([{ label: "", value: "" }])).toBeNull();
  });
  it("서버와 같은 한도: 6줄·항목 20자·내용 40자·둘 다 적기", () => {
    const full = Array.from({ length: 6 }, () => ({ label: "가".repeat(20), value: "나".repeat(40) }));
    expect(specsError(full)).toBeNull();
    expect(specsError([...full, { label: "용량", value: "350ml" }])).toContain("6줄");
    expect(specsError([{ label: "가".repeat(21), value: "내용" }])).toContain("20자");
    expect(specsError([{ label: "용량", value: "가".repeat(41) }])).toContain("40자");
    expect(specsError([{ label: "용량", value: "" }])).toContain("모두");
    expect(specsError([{ label: "", value: "350ml" }])).toContain("모두");
    expect(specsError([{ label: "용량", value: "😀".repeat(40) }])).toBeNull();
  });
  it("줄 더하기는 6줄에서 멈추고, 고치기·지우기는 그 줄만 바꾼다", () => {
    let lines = [{ label: "용량", value: "350ml" }];
    for (let i = 0; i < 10; i++) lines = addSpecLine(lines);
    expect(lines).toHaveLength(SPEC_LIMITS.lines);
    lines = updateSpecLine(lines, 1, { label: "무게" });
    expect(lines[1]).toEqual({ label: "무게", value: "" });
    lines = removeSpecLine(lines, 0);
    expect(lines[0].label).toBe("무게");
    expect(lines).toHaveLength(5);
  });
  it("빈 줄과 빈칸 차이는 바뀐 것으로 보지 않는다", () => {
    expect(sameSpecs([{ label: "용량", value: "350ml" }], [{ label: " 용량", value: "350ml" }, { label: "", value: "" }])).toBe(true);
    expect(sameSpecs([{ label: "용량", value: "350ml" }], [{ label: "용량", value: "450ml" }])).toBe(false);
  });
  it("판매 페이지 후보는 전부 받고 추천만 미리 고르며 6줄을 넘게 고르면 막는다", () => {
    const found = specCandidatesOf([
      { label: "소재", value: "면", recommended: true }, { label: "설명", value: "가".repeat(41), tooLong: true }, { label: "무게" },
    ]);
    expect(found[1]).toEqual({ label: "설명", value: "가".repeat(41), recommended: false, tooLong: true });
    expect(found[2]).toEqual({ label: "무게", value: "", recommended: false, tooLong: false });
    expect(recommendedIndexes(found)).toEqual([0]);
    expect(pickError(SPEC_LIMITS.lines)).toBeNull();
    expect(pickError(SPEC_LIMITS.lines + 2)).toContain("2줄을 빼 주세요");
  });
});
