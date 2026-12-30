import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, test, vi } from "vitest";
import { useLoad } from "@/application/shared/use-load";
import { PriceInput } from "./price-input";
import StorePage from "./store-page";

vi.mock("next/navigation", () => ({ useRouter: () => ({}) }));
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({}) }));
vi.mock("@/application/shared/use-shop", () => ({ useShop: () => ({ shopId: "shop" }) }));
vi.mock("@/application/product/use-documents", () => ({ useBrandDocuments: () => ({}) }));
vi.mock("@/ui/shared/shop-switcher", () => ({ ShopSwitcher: () => null }));
vi.mock("./documents-panel", () => ({ DocumentsPanel: () => null }));
vi.mock("@/application/shared/use-load", () => ({ useLoad: vi.fn() }));

const product = { id: "p", name: "제품", price: "39000" };
function loaded(data: unknown) {
  vi.mocked(useLoad).mockReturnValue({ data, loading: false, error: null, reload: vi.fn(), setData: vi.fn() });
}

test("내 저장소에서 원화 가격을 읽기 쉽게 표시한다", () => {
  loaded([{ product, counts: { confirmed: 1, pending: 0, photos: 0 } }]);
  expect(renderToStaticMarkup(createElement(StorePage))).toContain("39,000원");
});

test("가격 칸의 원화 표시는 입력 동작을 일으키지 않는다", () => {
  const onChange = vi.fn();
  const html = renderToStaticMarkup(createElement(PriceInput, { value: "39000", onChange, placeholder: "가격" }));
  expect(html).toContain('value="39,000원"');
  expect(onChange).not.toHaveBeenCalled();
});
