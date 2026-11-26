import { expect, it } from "vitest";
import { noticeGroups, noticePlace } from "./notices";

it("확인이 필요한 곳을 맨 앞에, 빈 묶음은 빼고 보여 준다", () => {
  const groups = noticeGroups([
    { kind: "FIXED", card: 5, slot: "body", message: "줄였어요" },
    { kind: "CHECK", card: 6, slot: "body", message: "확인해 주세요" },
  ]);
  expect(groups.map((g) => g.title)).toEqual(["확인이 필요한 곳", "자동으로 고친 곳"]);
  expect(noticeGroups(undefined)).toEqual([]);
});

it("안내 위치를 한국어로 쓴다", () => {
  expect(noticePlace({ card: 3, slot: "title" })).toBe("3번 카드 제목");
  expect(noticePlace({ card: 0, slot: "caption" })).toBe("캡션");
  expect(noticePlace({ kind: "DROPPED", card: 0 })).toBe("");
});


it("문구 품질 안내는 법규 안내와 다른 묶음으로 보인다", () => {
  const groups = noticeGroups([{ kind: "STYLE", card: 4, slot: "body", message: "말투를 맞춰 주세요" }]);
  expect(groups.map((g) => g.title)).toEqual(["다듬으면 좋은 문구"]);
  expect(groups.some((g) => g.kind === "CHECK")).toBe(false);
});
