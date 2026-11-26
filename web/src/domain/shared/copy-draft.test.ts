import { expect, it } from "vitest";
import { CAPTION_MAX, copyDraft, len } from "./copy-draft";

const content = {
  cards: [
    { index: 1, slots: [{ name: "title", text: "원래" }, { name: "body", text: "본문" }], limits: { title: 2 } },
    { index: 2, slots: [{ name: "title", text: "둘째" }] },
  ],
  caption: "캡션",
  hashtags: ["#a", "#b"],
};

it("공백만 바뀐 입력은 변경에서 빼고 빈 값·빠진 원문도 처리한다", () => {
  const draft = copyDraft(content, { "1:title": " 원래 ", "1:body": "본문" }, " 캡션 ", "#a, #b #");
  expect(draft.dirty).toBe(false);
  expect(draft.changes).toEqual({ cards: [], caption: undefined, hashtags: undefined });
  expect(copyDraft({}, {}, "", "").dirty).toBe(false);
  expect(draft.original(3, "title")).toBe("");
  expect(draft.value(2, "title")).toBe("둘째");
});

it("카드별로 바뀐 칸만 모으고 입력한 공백과 빈 문자열을 저장한다", () => {
  const draft = copyDraft(content, { "1:title": " 새 ", "1:body": "", "2:title": "다른" }, " 새 캡션 ", "#c, #d");
  expect(draft.dirty).toBe(true);
  expect(draft.changes).toEqual({
    cards: [{ index: 1, slots: { title: " 새 ", body: "" } }, { index: 2, slots: { title: "다른" } }],
    caption: " 새 캡션 ", hashtags: ["#c", "#d"],
  });
  expect(content.cards[0].slots[0].text).toBe("원래");
});

it("코드 포인트로 카드와 캡션의 경계를 검사하고 제한 없는 칸은 허용한다", () => {
  expect(len("😀가")).toBe(2);
  expect(copyDraft(content, { "1:title": "😀가", "1:body": "가".repeat(5000) }, "가".repeat(CAPTION_MAX), "").overLimit).toBe(false);
  expect(copyDraft(content, { "1:title": "😀가나" }, "", "").overLimit).toBe(true);
  expect(copyDraft(content, {}, "😀".repeat(CAPTION_MAX + 1), "").overLimit).toBe(true);
  expect(copyDraft({ cards: [{ index: 1, slots: [{ name: "title", text: "초과 문장" }], limits: { title: 2 } }] }, {}, "", "").overLimit).toBe(true);
});

it("기존 태그 6개는 보존하고 바꾼 태그에만 5개 제한을 적용한다", () => {
  const hashtags = ["#a", "#b", "#c", "#d", "#e", "#f"];
  const unchanged = copyDraft({ hashtags }, {}, "새 캡션", hashtags.join(" "));
  expect(unchanged.overLimit).toBe(false);
  expect(unchanged.changes.hashtags).toBeUndefined();
  expect(copyDraft({ hashtags }, {}, "", "#a #b #c #d #e #g").overLimit).toBe(true);
  expect(copyDraft({ hashtags }, {}, "", "#a #b #c #d #e").overLimit).toBe(false);
});
