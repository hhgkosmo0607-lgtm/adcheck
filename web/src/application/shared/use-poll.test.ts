import { expect, test } from "vitest";
import { pollDelay } from "./use-poll";

test("다시 읽는 간격은 시간이 지날수록 벌어진다", () => {
  expect(pollDelay(0)).toBe(2000);
  expect(pollDelay(59_999)).toBe(2000);
  expect(pollDelay(60_000)).toBe(5000);
  expect(pollDelay(599_999)).toBe(5000);
  expect(pollDelay(600_000)).toBe(30_000);
});
