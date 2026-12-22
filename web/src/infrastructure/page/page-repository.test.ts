import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { ApiError } from "@/application/shared/api-error";

const auth = vi.hoisted(() => ({ getSession: vi.fn(), refreshSession: vi.fn(), signOut: vi.fn() }));
vi.mock("../auth/auth", () => ({ API_URL: "http://localhost:8080", ...auth }));
// openapi-fetch는 클라이언트를 만들 때 fetch를 잡으므로 import 전에 가짜 함수를 넣는다.
const fetchMock = vi.hoisted(() => {
  const mock = vi.fn<typeof fetch>();
  vi.stubGlobal("fetch", mock);
  return mock;
});
import { pageRepository } from "./page-repository";

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const sent = (n = 0) => fetchMock.mock.calls[n][0] as Request;
const where = (r: Request) => [r.method, new URL(r.url).pathname + new URL(r.url).search];

beforeEach(() => {
  vi.resetAllMocks();
  vi.stubGlobal("fetch", fetchMock);
  auth.getSession.mockResolvedValue({ token: "test-token" });
  auth.refreshSession.mockResolvedValue(false);
});
afterEach(() => vi.unstubAllGlobals());

it("만들기는 제품 아래에 종류와 선택을 보내고 번호를 받는다", async () => {
  fetchMock.mockResolvedValue(json({ id: "page" }, 202));
  const body = { kind: "BLOG" as const, includePrice: true, tone: "편하게" };
  await expect(pageRepository.create({ productId: "prod" }, body)).resolves.toEqual({ id: "page" });
  expect(where(sent())).toEqual(["POST", "/api/products/prod/pages"]);
  expect(await sent().json()).toEqual(body);
  expect(sent().headers.get("Authorization")).toBe("Bearer test-token");
});

it("목록·조회·다시 만들기·지우기는 설계 문서의 경로를 쓴다", async () => {
  fetchMock.mockResolvedValueOnce(json([{ id: "page" }])).mockResolvedValueOnce(json({ id: "page", status: "RUNNING" }))
    .mockResolvedValueOnce(json({ id: "page" }, 202)).mockResolvedValueOnce(new Response(null, { status: 204 }));
  await expect(pageRepository.list({ productId: "prod" })).resolves.toEqual([{ id: "page" }]);
  await expect(pageRepository.get({ id: "page" })).resolves.toMatchObject({ status: "RUNNING" });
  await expect(pageRepository.retry({ id: "page" })).resolves.toEqual({ id: "page" });
  await expect(pageRepository.remove({ id: "page" })).resolves.toBeUndefined();
  expect(fetchMock.mock.calls.map(call => where(call[0] as Request))).toEqual([
    ["GET", "/api/products/prod/pages"], ["GET", "/api/pages/page"], ["POST", "/api/pages/page/retry"], ["DELETE", "/api/pages/page"],
  ]);
});

it.each([
  { sectionIndex: 0, blockIndex: 1, text: "고친 글" },
  { sectionIndex: 0, blockIndex: 1, remove: true as const },
])("블록 고치기·지우기는 PATCH 본문을 그대로 보내고 다시 검수한 결과를 받는다", async body => {
  fetchMock.mockResolvedValue(json({ id: "page", report: { passed: true } }));
  await expect(pageRepository.patchBlock({ id: "page" }, body)).resolves.toEqual({ id: "page", report: { passed: true } });
  expect(where(sent())).toEqual(["PATCH", "/api/pages/page/blocks"]);
  expect(await sent().json()).toEqual(body);
});

it("구역 순서·지우기·사진 바꾸기는 구역 경로로 보내고 다시 검수한 결과를 받는다", async () => {
  fetchMock.mockImplementation(async () => json({ id: "page" }));
  await expect(pageRepository.reorderSections({ id: "page" }, [1, 0, 2])).resolves.toEqual({ id: "page" });
  await expect(pageRepository.removeSection({ id: "page", index: 2 })).resolves.toEqual({ id: "page" });
  await expect(pageRepository.changeSectionPhoto({ id: "page", index: 1 }, "ph1")).resolves.toEqual({ id: "page" });
  await expect(pageRepository.changeSectionPhoto({ id: "page", index: 0 }, null)).resolves.toEqual({ id: "page" });
  expect(fetchMock.mock.calls.map(call => where(call[0] as Request))).toEqual([
    ["PUT", "/api/pages/page/sections/order"], ["DELETE", "/api/pages/page/sections/2"],
    ["PUT", "/api/pages/page/sections/1/photo"], ["PUT", "/api/pages/page/sections/0/photo"],
  ]);
  expect(await sent(0).json()).toEqual({ order: [1, 0, 2] });
  expect(await sent(2).json()).toEqual({ photoId: "ph1" });
  expect(await sent(3).json()).toEqual({ photoId: null });
});

it("다른 참고 이미지는 구역 번호만 보내고 서버가 고른 결과를 받는다", async () => {
  fetchMock.mockResolvedValue(json({ id: "page" }));
  await expect(pageRepository.anotherStockPhoto({ id: "page", index: 2 })).resolves.toEqual({ id: "page" });
  expect(where(sent())).toEqual(["POST", "/api/pages/page/sections/2/stock-photo"]);
  expect(sent().body).toBeNull();
});

it("내보내기는 형식을 쿼리로 보내고, 검수 미통과 409는 ApiError로 알린다", async () => {
  fetchMock.mockResolvedValueOnce(json({ format: "md", content: "# 제목" })).mockResolvedValueOnce(json({ detail: "검수를 통과하지 못했어요" }, 409));
  await expect(pageRepository.export({ id: "page", format: "md" })).resolves.toEqual({ format: "md", content: "# 제목" });
  expect(where(sent())).toEqual(["GET", "/api/pages/page/export?format=md"]);
  const error = await pageRepository.export({ id: "page", format: "html" }).catch(e => e);
  expect(error).toBeInstanceOf(ApiError);
  expect(error).toMatchObject({ status: 409, message: "검수를 통과하지 못했어요" });
  expect(where(sent(1))).toEqual(["GET", "/api/pages/page/export?format=html"]);
});

it("상세페이지 구성 선택지는 서버가 이름·설명과 함께 보낸다", async () => {
  const options = [{ kind: "CLOTHING", label: "의류", hint: "특징 · 핏·소재" }];
  fetchMock.mockResolvedValue(json(options));
  await expect(pageRepository.categories()).resolves.toEqual(options);
  expect(where(sent())).toEqual(["GET", "/api/pages/categories"]);
});

it("다시 검수는 글 아래 check에 POST하고 새 결과를 받는다", async () => {
  fetchMock.mockResolvedValue(json({ id: "page", report: { passed: true } }));
  await expect(pageRepository.recheck({ id: "page" })).resolves.toMatchObject({ report: { passed: true } });
  expect(where(sent())).toEqual(["POST", "/api/pages/page/check"]);
});
