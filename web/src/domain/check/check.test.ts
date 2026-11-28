import { expect, test } from "vitest";
import { TEXT_MAX, tooLong, charCount, findingReason, fixGuide, highlight, markFound, orderedFindings, readReview, reviewInput, reviewSummary } from "./check";
import type { TextFinding } from "./types";

const text = "이 텀블러는 용량이 350ml예요. 세계 최고의 보온력! 매일 들고 다녀요.";
const findings: TextFinding[] = [
  { rule: "MEANING", severity: "CHECK", sentence: "매일 들고 다녀요.", message: "자료에 없는 내용이에요" },
  { rule: "NUMBER", severity: "FAIL", sentence: "이 텀블러는 용량이 350ml예요.", found: "350ml", suggest: "500ml", message: "자료에는 500ml예요" },
  { rule: "SUPERLATIVE", severity: "FAIL", sentence: "세계 최고의 보온력!", found: "세계 최고" },
];

test("글이 비었으면 요청하지 않고, 글은 고치지 않고 그대로 보낸다", () => {
  expect(reviewInput("  \n", true)).toBeNull();
  expect(reviewInput(" 글 ", false)).toEqual({ text: " 글 ", sponsored: false });
  expect(charCount("가나 다😀")).toBe(5);
  expect(tooLong("가".repeat(TEXT_MAX))).toBe(false);
  expect(reviewInput("가".repeat(TEXT_MAX + 1), false)).toBeNull();
});

test("응답 읽기: findings가 null이어도, 빈 칸이 null이어도 깨지지 않는다", () => {
  expect(readReview({ passed: true, findings: null })).toEqual({ passed: true, findings: [] });
  expect(readReview(null)).toEqual({ passed: false, findings: [] });
  expect(readReview({ passed: false, findings: [{ rule: "NUMBER", severity: "FAIL", sentence: "문장", found: null, suggest: "", message: null }, null, { rule: "X", severity: "모름" }] }).findings).toEqual([
    { rule: "NUMBER", severity: "FAIL", sentence: "문장", found: null, suggest: null, message: null },
    { rule: "X", severity: "CHECK", sentence: null, found: null, suggest: null, message: null },
  ]);
});

test("고쳐야 할 것이 앞에 오고, 요약은 통과 여부와 개수", () => {
  expect(orderedFindings({ findings }).map(f => f.rule)).toEqual(["NUMBER", "SUPERLATIVE", "MEANING"]);
  expect(reviewSummary({ passed: false, findings })).toEqual({ passed: false, title: "고쳐야 할 곳이 있어요", detail: "고쳐야 할 곳 2개 · 확인하면 좋은 곳 1개" });
  expect(reviewSummary({ passed: true, findings: [] })).toMatchObject({ title: "검수를 통과했어요", detail: "걸린 곳이 없어요" });
  expect(reviewSummary({ passed: true, findings: [findings[0]] }).detail).toBe("확인하면 좋은 곳 1개");
});

test("규칙은 쉬운 말로, 모르는 규칙도 영어 이름을 보이지 않는다", () => {
  expect(findingReason(findings[1])).toBe("자료와 다른 숫자: 자료에는 500ml예요");
  expect(findingReason({ rule: "RETIRED_VALUE" })).toBe("지금은 쓰지 않는 이전 값");
  expect(findingReason({ rule: "RETIRED_VALUE", message: "이전 값입니다: 320g (지금 값: 350g)" })).toBe("지금은 쓰지 않는 이전 값: 320g (지금 값: 350g)");
  expect(findingReason({ rule: "SOMETHING_NEW" })).toBe("확인이 필요한 곳");
});

test("걸린 말은 문장 안에서 한 곳만 강조한다", () => {
  expect(markFound("용량이 350ml예요. 350ml!", "350ml")).toEqual([{ text: "용량이 ", hit: false }, { text: "350ml", hit: true }, { text: "예요. 350ml!", hit: false }]);
  expect(markFound("세계 최고", "세계 최고")).toEqual([{ text: "세계 최고", hit: true }]);
  expect(markFound("문장", "없는 말")).toEqual([{ text: "문장", hit: false }]);
  expect(markFound("문장", null)).toEqual([{ text: "문장", hit: false }]);
});

test("원문에서 걸린 문장을 색으로 나눈다. 못 찾은 문장은 건너뛰고 원문은 한 글자도 잃지 않는다", () => {
  const ordered = orderedFindings({ findings });
  const segments = highlight(text, [...ordered, { rule: "LEFTOVER", severity: "FAIL", sentence: "원문에 없는 문장" }, { rule: "DISCLOSURE", severity: "FAIL" }]);
  expect(segments.map(s => s.text).join("")).toBe(text);
  expect(segments.filter(s => s.finding !== null).map(s => [s.finding, s.tone])).toEqual([[0, "bad"], [1, "bad"], [2, "warn"]]);
  expect(highlight(text, [])).toEqual([{ text, finding: null, tone: null }]);
});

test("같은 문장에 지적이 둘이면 원문에는 한 번만 표시한다 (겹치지 않게)", () => {
  const twice = highlight("최고예요. 최고예요.", [{ rule: "A", severity: "FAIL", sentence: "최고예요." }, { rule: "B", severity: "CHECK", sentence: "최고예요." }]);
  expect(twice.map(s => [s.text, s.finding])).toEqual([["최고예요.", 0], [" ", null], ["최고예요.", 1]]);
  const same = highlight("한 번만.", [{ rule: "A", severity: "FAIL", sentence: "한 번만." }, { rule: "B", severity: "CHECK", sentence: "한 번만." }]);
  expect(same).toEqual([{ text: "한 번만.", finding: 0, tone: "bad" }]);
});

test("수정 안내: 인사 → 번호 목록(문장 → 이유 → 바꿀 값) → 마무리", () => {
  expect(fixGuide({ findings }, "데일리 텀블러")).toBe([
    "안녕하세요. 보내 주신 ‘데일리 텀블러’ 글 잘 받았어요. 아래 3곳을 고쳐 주시면 올릴 수 있어요.",
    [
      "1. “이 텀블러는 용량이 350ml예요.”\n   - 이유: 자료와 다른 숫자: 자료에는 500ml예요\n   - 바꿀 값: ‘350ml’ → ‘500ml’",
      "2. “세계 최고의 보온력!”\n   - 이유: 근거 없는 최고·비교 표현\n   - 걸린 말: ‘세계 최고’",
      "3. “매일 들고 다녀요.”\n   - 이유: 자료와 뜻이 다른 문장: 자료에 없는 내용이에요 (확인 부탁드려요)",
    ].join("\n\n"),
    "고친 글을 다시 보내 주시면 한 번 더 확인할게요. 감사합니다.",
  ].join("\n\n"));
});

test("수정 안내: 문장 없는 지적은 '글 전체', 확인 권장만 있으면 부탁하는 말로, 지적이 없으면 만들지 않는다", () => {
  const guide = fixGuide({ findings: [{ rule: "MISSING_DISCLOSURE", severity: "CHECK", suggest: "#광고" }] });
  expect(guide).toContain("보내 주신 글 잘 받았어요. 올리기 전에 아래 1곳만 한 번 확인해 주세요.");
  expect(guide).toContain("1. 글 전체\n   - 이유: 광고·협찬 표시 없음 (확인 부탁드려요)\n   - 바꿀 값: ‘#광고’");
  expect(fixGuide({ findings: [] })).toBeNull();
});
