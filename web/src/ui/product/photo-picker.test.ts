import { expect, it, vi } from "vitest";
import { createElement } from "react";
import { renderToStaticMarkup } from "react-dom/server";
import { PhotoPicker } from "./photo-picker";
vi.mock("@/application/repositories", () => ({ useRepositories: () => ({}) }));

it("분석 전 사진에만 분석 중 표시를 붙이고 옛 응답도 보여 준다", () => {
  const html = renderToStaticMarkup(createElement(PhotoPicker, { productId: "p", onChange: vi.fn(), photos: [
      { id: "a", analysisStatus: "PENDING" }, { id: "b", analysisStatus: "AI" }, { id: "c", analysisStatus: "USER" }, { id: "d" },
    ] }));
  expect(html.match(/분석 중/g)).toHaveLength(1);
  expect(html.match(/<figure/g)).toHaveLength(4);
});
