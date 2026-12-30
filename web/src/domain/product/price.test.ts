import { expect, test } from "vitest";
import { displayPrice } from "./price";

test.each([
  ["39000", "39,000원"], ["39,000", "39,000원"], ["39000 원", "39,000원"], ["39,000원", "39,000원"],
  ["0", "0원"], ["10000000000000001", "10,000,000,000,000,001원"],
  ["", ""], ["가격 문의", "가격 문의"], ["2만 원부터", "2만 원부터"], ["19,00", "19,00"],
])("가격 %s 표시", (raw, expected) => expect(displayPrice(raw)).toBe(expected));
