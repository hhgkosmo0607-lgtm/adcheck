import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, it, vi } from "vitest";
import { readFacts } from "@/domain/product/facts";
import { FactList } from "./fact-list";

vi.mock("@/application/repositories", () => ({ useRepositories: () => ({}) }));

const old = { id: "a", content: "가방 무게는 350g입니다.", source: { kind: "DOCUMENT", name: "안내서.txt" } };
const fresh = { id: "b", content: "데일리 크로스백의 무게는 400g이다", source: { kind: "DOCUMENT", name: "가격.xlsx" } };
const conflicts = [{ factId: "b", currentId: "a", value: "400g", currentValue: "350g", unit: "g" }];

it("첫 화면에서 충돌한 대기 사실은 출처와 교체·버리기·둘 다 확정을 보여 준다", () => {
  const html = renderToStaticMarkup(createElement(FactList, {
    productId: "bag", onChange: vi.fn(), facts: readFacts([old, { ...fresh, status: "PENDING" }]), review: { conflicts },
  }));
  expect(html).toContain("이미 확정한 사실과 값이 달라요: 350g ↔ 400g");
  expect(html).toContain("안내서.txt");
  expect(html).toContain("가격.xlsx");
  const card = html.split('aria-labelledby="facts-clash"')[1].split("</section>")[0];
  expect([...card.matchAll(/<button[^>]*>([^<]+)<\/button>/g)].map(match => match[1])).toEqual([
    "새 값으로 바꾸기", "버리기", "서로 다른 거예요, 둘 다 확정",
  ]);
  expect(html).not.toContain("facts-pending");
  expect(html).not.toContain(">확정</button>");
});

it("확정 사이의 충돌은 양쪽에 경고하고 중복 대기는 버릴 수 있게 남긴다", () => {
  const html = renderToStaticMarkup(createElement(FactList, {
    productId: "bag", onChange: vi.fn(), facts: readFacts([old, fresh, { id: "water", content: "생활 방수" }, { id: "c", content: "생활 방수가 됩니다", status: "PENDING" }]),
    review: { conflicts, matchesConfirmed: ["c"] },
  }));
  expect(html.match(/값이 다른 확정 사실이 있어요: 400g ↔ 350g/g)).toHaveLength(2);
  expect(html).toContain("값이 다른 확정 사실이 있어요. 서로 다른 것이면 그대로 두셔도 돼요.");
  expect(html).not.toContain("고치거나 지워 주세요");
  expect(html).not.toContain("새 값으로 바꾸기");
  expect(html).toContain("이미 확정한 사실과 같아요");
  expect(html).toContain("버리기");
});
