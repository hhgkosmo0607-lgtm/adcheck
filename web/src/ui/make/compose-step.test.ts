import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, test, vi } from "vitest";
import { useLoad } from "@/application/shared/use-load";
import { ComposeStep } from "./compose-step";

vi.mock("next/navigation", () => ({ useRouter: () => ({}) }));
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({ browser: { kept: () => null } }) }));
vi.mock("@/application/account/use-credits", () => ({ useCredits: () => ({}) }));
vi.mock("@/application/shared/use-load", () => ({ useLoad: vi.fn() }));

const product = { id: "p", name: "제품", price: "39000" };
function loaded(data: unknown) {
  vi.mocked(useLoad).mockReturnValue({ data, loading: false, error: null, reload: vi.fn(), setData: vi.fn() });
}

test("가격 넣기는 표시만 바꾸고 제품의 가격은 그대로 둔다", () => {
  loaded({ detail: { product, facts: [{ id: "f", code: "f", content: "면 소재" }] }, notices: [], categories: [] });
  expect(renderToStaticMarkup(createElement(ComposeStep, { productId: "p" }))).toContain("(39,000원)");
  expect(product.price).toBe("39000");
});
