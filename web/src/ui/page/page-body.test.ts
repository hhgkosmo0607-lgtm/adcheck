import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { expect, test, vi } from "vitest";
import type { PageView } from "@/domain/page/types";
import { PageBody } from "./page-body";

vi.mock("@/ui/shared/confirm", () => ({ useConfirm: () => vi.fn() }));

const page: PageView = {
  id: "post", productId: "p", kind: "BLOG", status: "DONE",
  sections: [
    { kind: "INTRO", photoUrl: "/signed.jpg", photoId: "cover" },
    { kind: "BODY", stockPhoto: { provider: "Pexels", providerPhotoId: "7", photographer: "Kim & Lee",
      photographerUrl: "https://www.pexels.com/@kl", photoPageUrl: "https://www.pexels.com/photo/7/",
      imageUrl: "/examples/photos/app-1.jpg", stock: true } },
  ],
};
function render(post: PageView) {
  const actions = { busy: null, edit: vi.fn(), remove: vi.fn(), moveSection: vi.fn(), removeSection: vi.fn(),
    changePhoto: vi.fn(), anotherStockPhoto: vi.fn() };
  return renderToStaticMarkup(createElement(PageBody, { page: post, actions, highlight: null }));
}

test("제품 사진과 참고 이미지를 구분하고 작가·원문·Pexels 링크를 표시한다", () => {
  const html = render({ ...page, photos: [{ id: "cover", url: "/signed.jpg" }] });
  expect(html).toContain('src="/signed.jpg"');
  expect(html).toContain('src="/examples/photos/app-1.jpg"');
  expect(html).toContain("참고 이미지 · 사진: ");
  expect(html).toContain("Kim &amp; Lee</a> / ");
  for (const path of ["", "@kl", "photo/7/"]) expect(html).toContain('href="https://www.pexels.com/' + path + '"');
  expect(html).toContain("제품 사진으로 바꾸기");
});

test("제품 사진 목록이 비어 있어도 참고 이미지를 다시 고르거나 뺄 수 있다", () => {
  const html = render({ ...page, photos: [] });
  expect(html).toContain("다른 참고 이미지");
  expect(html).toContain("참고 이미지 빼기");
  expect(html).not.toContain("제품 사진으로 바꾸기");
});
