import { expect, test } from "vitest";
import { chosenFactCodes } from "./request";

test("만들기에서 고른 사실은 그 제품 하나로 만드는 광고에만 보낸다", () => {
  const codes = ["fact_01", "fact_03"];
  expect(chosenFactCodes("PRODUCTS", ["p1"], "p1", codes)).toEqual(codes);
  // 다른 제품을 고르거나, 제품을 더하거나, 주제 정보글이면 보내지 않는다 (확정 사실을 모두 쓴다)
  expect(chosenFactCodes("PRODUCTS", ["p2"], "p1", codes)).toBeUndefined();
  expect(chosenFactCodes("PRODUCTS", ["p1", "p2"], "p1", codes)).toBeUndefined();
  expect(chosenFactCodes("TOPIC", ["p1"], "p1", codes)).toBeUndefined();
  expect(chosenFactCodes("PRODUCTS", ["p1"], "p1", [])).toBeUndefined();
  expect(chosenFactCodes("PRODUCTS", ["p1"], null, codes)).toBeUndefined();
});
