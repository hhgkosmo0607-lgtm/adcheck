import { afterEach, beforeEach, expect, it, vi } from "vitest";
import { ApiError } from "@/application/shared/api-error";
import { clashesFromError } from "@/domain/product/facts";

const auth = vi.hoisted(() => ({ getSession: vi.fn(), refreshSession: vi.fn(), signOut: vi.fn() }));
vi.mock("../auth/auth", () => ({ API_URL: "http://localhost:8080", ...auth }));
// openapi-fetch는 클라이언트를 만들 때 fetch를 잡으므로 import 전에 가짜 함수를 넣는다.
const fetchMock = vi.hoisted(() => {
  const mock = vi.fn<typeof fetch>();
  vi.stubGlobal("fetch", mock);
  return mock;
});
import { productRepository } from "./product-repository";

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const sent = (n = 0) => fetchMock.mock.calls[n][0] as Request;
const where = (r: Request) => [r.method, new URL(r.url).pathname];
const pending = { id: "f2", code: "fact_02", content: "용량 500ml", status: "PENDING", source: { kind: "DOCUMENT", name: "제안서.pdf", locator: "3쪽", quote: "용량은 500ml" } };
const current = { id: "f1", code: "fact_01", content: "용량 480ml" };

beforeEach(() => {
  vi.resetAllMocks();
  vi.stubGlobal("fetch", fetchMock);
  auth.getSession.mockResolvedValue({ token: "test-token" });
  auth.refreshSession.mockResolvedValue(false);
});
afterEach(() => vi.unstubAllGlobals());

it("확정은 사실 경로에 POST하고, 새 칸이 없는 응답도 확정·직접 입력으로 읽는다", async () => {
  fetchMock.mockResolvedValue(json({ id: "f2", code: "fact_02", content: "용량 500ml" }));
  await expect(productRepository.confirmFact({ factId: "f2" })).resolves.toMatchObject({ id: "f2", status: "CONFIRMED", source: { kind: "MANUAL" } });
  expect(where(sent())).toEqual(["POST", "/api/facts/f2/confirm"]);
  expect(new URL(sent().url).search).toBe("");
  expect(sent().headers.get("Authorization")).toBe("Bearer test-token");
});

it("둘 다 확정은 대기 사실의 확정 경로에 keepBoth=true를 보낸다", async () => {
  fetchMock.mockResolvedValue(json({ ...pending, status: "CONFIRMED" }));
  await expect(productRepository.confirmFact({ factId: "f2", keepBoth: true })).resolves.toMatchObject({ id: "f2", status: "CONFIRMED" });
  expect(where(sent())).toEqual(["POST", "/api/facts/f2/confirm"]);
  expect(new URL(sent().url).search).toBe("?keepBoth=true");
});

it("값이 다른 확정 사실이 있으면 409 ApiError 본문에서 짝을 읽을 수 있다", async () => {
  fetchMock.mockResolvedValue(json({ detail: "값이 다른 사실이 있어요", clashes: [{ pending, current, unit: "ml", pendingValue: "500", currentValue: "480" }] }, 409));
  const error = await productRepository.confirmFact({ factId: "f2" }).catch(e => e);
  expect(error).toBeInstanceOf(ApiError);
  expect(error.status).toBe(409);
  expect(clashesFromError(error.body)).toMatchObject([{ pending: { id: "f2", status: "PENDING" }, current: { id: "f1", status: "CONFIRMED" }, unit: "ml" }]);
});

it("값이 다른 사실 목록·새 값으로 바꾸기·되돌리기는 설계 문서의 경로와 본문을 쓴다", async () => {
  fetchMock.mockResolvedValueOnce(json([{ pending, current, unit: "ml", pendingValue: "500", currentValue: "480" }]))
    .mockResolvedValueOnce(json({ adopted: { ...pending, status: "CONFIRMED" }, retired: { ...current, status: "RETIRED", replacedBy: "f2" } }))
    .mockResolvedValueOnce(json({ ...current, status: "CONFIRMED" }));
  await expect(productRepository.factClashes({ id: "prod" })).resolves.toHaveLength(1);
  await expect(productRepository.adoptFact({ factId: "f2" }, { replaces: "f1" })).resolves.toMatchObject({ adopted: { status: "CONFIRMED" }, retired: { status: "RETIRED", replacedBy: "f2" } });
  await expect(productRepository.restoreFact({ factId: "f1" })).resolves.toMatchObject({ id: "f1", status: "CONFIRMED" });
  expect(fetchMock.mock.calls.map(call => where(call[0] as Request))).toEqual([
    ["GET", "/api/products/prod/fact-clashes"], ["POST", "/api/facts/f2/adopt"], ["POST", "/api/facts/f1/restore"],
  ]);
  expect(await sent(1).json()).toEqual({ replaces: "f1" });
});

it("문서는 file 칸에 그대로 올리고, 목록은 읽기 좋게 정리하고, 지우기는 문서 경로에 DELETE한다", async () => {
  fetchMock.mockResolvedValueOnce(json({ id: "doc" }, 202))
    .mockResolvedValueOnce(json([{ id: "doc", name: "제안서.pdf", status: "RUNNING", stage: "FACTS", factCount: null, unreadPages: null, error: null, createdAt: "2026-11-26T00:00:00Z" }]))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  const file = new File(["내용"], "제안서.pdf", { type: "application/pdf" });
  await expect(productRepository.uploadDocument("prod", file)).resolves.toEqual({ id: "doc" });
  const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
  expect([init.method, new URL(url).pathname]).toEqual(["POST", "/api/products/prod/documents"]);
  expect((init.body as FormData).get("file")).toBe(file);
  expect((init.headers as Record<string, string>).Authorization).toBe("Bearer test-token");
  await expect(productRepository.documents({ id: "prod" })).resolves.toMatchObject([{ id: "doc", status: "RUNNING", stage: "FACTS", factCount: null }]);
  await expect(productRepository.removeDocument({ id: "doc" })).resolves.toBeUndefined();
  expect(where(sent(1))).toEqual(["GET", "/api/products/prod/documents"]);
  expect(where(sent(2))).toEqual(["DELETE", "/api/documents/doc"]);
});

it("문서 올리기가 거절되면 서버 문구를 ApiError로 알린다", async () => {
  fetchMock.mockResolvedValue(json({ detail: "30MB를 넘는 문서예요" }, 413));
  await expect(productRepository.uploadDocument("prod", new File(["x"], "큰.pdf"))).rejects.toMatchObject({ status: 413, message: "30MB를 넘는 문서예요" });
});

it("받은 글 검수는 글과 협찬 여부를 보내고, 서버에 아직 없으면 404 ApiError로 알린다", async () => {
  fetchMock.mockResolvedValueOnce(json({ passed: false, findings: [{ rule: "NUMBER", severity: "FAIL", sentence: "용량은 350ml", found: "350ml", suggest: "500ml", message: null }] }))
    .mockResolvedValueOnce(json({ status: 404, detail: "No static resource" }, 404));
  await expect(productRepository.reviewText({ id: "prod" }, { text: "용량은 350ml", sponsored: true })).resolves.toEqual({
    passed: false, findings: [{ rule: "NUMBER", severity: "FAIL", sentence: "용량은 350ml", found: "350ml", suggest: "500ml", message: null }],
  });
  expect(where(sent())).toEqual(["POST", "/api/products/prod/text-reviews"]);
  expect(await sent().json()).toEqual({ text: "용량은 350ml", sponsored: true });
  await expect(productRepository.reviewText({ id: "prod" }, { text: "글", sponsored: false })).rejects.toMatchObject({ status: 404 });
});
