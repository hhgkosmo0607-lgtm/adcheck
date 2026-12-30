import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, test, vi } from "vitest";
import { BrandProducts } from "./brand-products";

vi.mock("next/navigation", () => ({ useRouter: () => ({}) }));
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({}) }));

test("브랜드 제품 목록에서 가격을 원화로 표시한다", () => {
  const products = [{ id: "p", name: "제품", price: "39000" }];
  expect(renderToStaticMarkup(createElement(BrandProducts, { brandId: "shop", products }))).toContain("39,000원");
});
