import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError } from "@/application/shared/api-error";
import { brandRepository } from "../brand/brand-repository";
import { productRepository } from "../product/product-repository";
import { contentRepository } from "../content/content-repository";
import { accountRepository } from "../account/account-repository";
import { OfflineError } from "./http";

const auth = vi.hoisted(() => ({ getSession: vi.fn(), refreshSession: vi.fn(), signOut: vi.fn() }));
vi.mock("../auth/auth", () => ({ API_URL: "http://localhost:8080", ...auth }));

// openapi-fetch는 클라이언트를 만들 때 fetch를 잡으므로 import 전에 가짜 함수를 넣는다.
const fetchMock = vi.hoisted(() => {
  const mock = vi.fn<typeof fetch>();
  vi.stubGlobal("fetch", mock);
  return mock;
});
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), {
  status, headers: { "Content-Type": "application/json" },
});

beforeEach(() => {
  vi.resetAllMocks();
  vi.stubGlobal("fetch", fetchMock);
  vi.stubGlobal("Image", class { naturalWidth = 800; naturalHeight = 600; decode() { return Promise.resolve(); } });
  auth.getSession.mockResolvedValue({ token: "test-token", email: "test@example.invalid" });
  auth.refreshSession.mockResolvedValue(false);
  auth.signOut.mockResolvedValue(undefined);
});
afterEach(() => vi.unstubAllGlobals());

describe("저장소로 옮긴 뒤에도 응답 계약을 지킨다", () => {
  it.each([
    { lines: [{ label: "소재", value: "면 100%" }], source: "table" },
    { lines: [], source: "none" },
  ])("상세 후보 조회는 저장 없이 후보와 출처만 받는다: $source", async candidates => {
    fetchMock.mockResolvedValue(json(candidates));
    await expect(productRepository.suggestSpecs({ id: "p" })).resolves.toEqual(candidates);
    expect(fetchMock).toHaveBeenCalledTimes(1);
    const request = fetchMock.mock.calls[0][0] as Request;
    expect(request.url).toBe("http://localhost:8080/api/products/p/spec-suggestions");
    expect(request.method).toBe("POST");
  });
  it("후기 후보는 제품의 전용 POST API에서 원문·출처 배열로 받는다", async () => {
    const candidates = [{ quote: "편해요", sourceUrl: "https://example.invalid/product" }];
    fetchMock.mockResolvedValue(json(candidates));
    await expect(productRepository.suggestReviews({ id: "p" })).resolves.toEqual(candidates);
    const request = fetchMock.mock.calls[0][0] as Request;
    expect(request.url).toBe("http://localhost:8080/api/products/p/review-suggestions");
    expect(request.method).toBe("POST");
  });

  it("상세 정보는 제품의 전용 PUT API에 줄 목록 전체를 보낸다", async () => {
    const lines = [{ label: "용량", value: "350ml" }];
    fetchMock.mockResolvedValue(json({ product: { id: "p", specs: { lines } } }));
    await expect(productRepository.setSpecs({ id: "p" }, { lines })).resolves.toEqual({ product: { id: "p", specs: { lines } } });
    const request = fetchMock.mock.calls[0][0] as Request;
    expect(request.url).toBe("http://localhost:8080/api/products/p/specs");
    expect(request.method).toBe("PUT");
    expect(await request.json()).toEqual({ lines });
  });

  it("사진 순서는 제품의 전용 PUT API에 사진 ID 전부를 순서대로 보낸다", async () => {
    fetchMock.mockResolvedValue(json({ product: { id: "p" }, photos: [{ id: "b" }, { id: "a" }] }));
    await expect(productRepository.reorderPhotos({ id: "p" }, { photoIds: ["b", "a"] }))
      .resolves.toEqual({ product: { id: "p" }, photos: [{ id: "b" }, { id: "a" }] });
    const request = fetchMock.mock.calls[0][0] as Request;
    expect(request.url).toBe("http://localhost:8080/api/products/p/photos/order");
    expect(request.method).toBe("PUT");
    expect(await request.json()).toEqual({ photoIds: ["b", "a"] });
  });

  it("GET 401이면 새 토큰으로 한 번 더 요청한다", async () => {
    fetchMock.mockResolvedValueOnce(json({}, 401)).mockResolvedValueOnce(json([{ id: "brand" }]));
    auth.refreshSession.mockResolvedValue(true);
    auth.getSession.mockResolvedValueOnce({ token: "old" }).mockResolvedValue({ token: "new" });
    await expect(brandRepository.list()).resolves.toEqual([{ id: "brand" }]);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    expect((fetchMock.mock.calls[0][0] as Request).headers.get("Authorization")).toBe("Bearer old");
    expect((fetchMock.mock.calls[1][0] as Request).headers.get("Authorization")).toBe("Bearer new");
    expect(auth.refreshSession).toHaveBeenCalledTimes(1);
  });

  it("본문 있는 POST 401은 재전송하지 않고 다시 누르도록 안내한다", async () => {
    fetchMock.mockResolvedValue(json({}, 401));
    auth.refreshSession.mockResolvedValue(true);
    await expect(brandRepository.create({ name: "브랜드" })).rejects.toMatchObject({
      status: 401, message: "로그인 정보를 새로 받았어요. 한 번 더 눌러주세요",
    });
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(auth.signOut).not.toHaveBeenCalled();
  });

  it("갱신할 수 없는 세션은 지우고 현재 주소를 담아 로그인으로 보낸다", async () => {
    const assign = vi.fn();
    vi.stubGlobal("window", { location: { pathname: "/home", search: "?brand=b", assign } });
    fetchMock.mockResolvedValue(json({}, 401));
    await expect(brandRepository.list()).rejects.toMatchObject({ status: 401, message: "로그인이 필요합니다" });
    expect(auth.signOut).toHaveBeenCalledOnce();
    expect(assign).toHaveBeenCalledWith("/login?next=%2Fhome%3Fbrand%3Db");
  });

  it("문장 고치기 422의 problems와 warnings를 오류 본문에 그대로 둔다", async () => {
    const body = { detail: "문장을 확인해주세요", problems: [{ code: "LENGTH" }], warnings: [{ code: "CHECK" }] };
    fetchMock.mockResolvedValue(json(body, 422));
    const error = await contentRepository.edit({ id: "c" }, { cards: [], acceptWarnings: false }).catch(e => e);
    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({ status: 422, message: body.detail, body });
  });

  it("경고 확인 후 저장 본문을 그대로 전달한다", async () => {
    fetchMock.mockResolvedValue(json({ version: 2 }));
    await expect(contentRepository.edit({ id: "c" }, { cards: [], acceptWarnings: true })).resolves.toEqual({ version: 2 });
    const req = fetchMock.mock.calls[0][0] as Request;
    expect(req.url).toBe("http://localhost:8080/api/contents/c/edit");
    expect(await req.json()).toEqual({ cards: [], acceptWarnings: true });
  });

  it("204 계정 삭제는 JSON 본문 없이 성공한다", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }));
    await expect(accountRepository.deleteAccount({ confirm: true })).resolves.toBeUndefined();
  });

  it("204 인스타 연결 없음은 null이다", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }));
    await expect(brandRepository.instagram("b")).resolves.toBeNull();
  });

  it("인스타 조회 실패는 기존 한국어 문구를 쓴다", async () => {
    fetchMock.mockResolvedValue(json({}, 500));
    await expect(brandRepository.instagram("b")).rejects.toMatchObject({ status: 500, message: "인스타 연결 정보를 불러오지 못했습니다" });
  });

  it.each([
    ["로고", "/api/brands/b/logo", (file: File) => brandRepository.uploadLogo("b", file)],
    ["주제 사진", "/api/brands/b/topic-photos", (file: File) => brandRepository.uploadTopicPhoto("b", file)],
    ["제품 사진", "/api/products/p/photos", (file: File) => productRepository.uploadPhoto("p", file)],
  ] as const)("%s는 인증 헤더와 multipart 파일로 올린다", async (_name, url, upload) => {
    fetchMock.mockResolvedValue(json({ id: "photo" }));
    const file = new File(["image"], "photo.jpg", { type: "image/jpeg" });
    await upload(file);
    const [input, init] = fetchMock.mock.calls[0];
    expect(input).toBe(`http://localhost:8080${url}`);
    expect(init?.headers).toEqual({ Authorization: "Bearer test-token" });
    expect(init?.method).toBe("POST");
    expect((init?.body as FormData).get("file")).toBe(file);
  });

  it.each([400, 413])("사진 오류 %i의 서버 안내를 그대로 전달한다", async status => {
    const detail = status === 413 ? "사진이 너무 커요. 한 장에 15MB까지 올릴 수 있어요" : "사진이 너무 작아요. 짧은 쪽이 400px 이상인 사진을 올려 주세요";
    fetchMock.mockResolvedValue(json({ detail }, status));
    await expect(productRepository.uploadPhoto("p", new File(["image"], "p.jpg", { type: "image/jpeg" }))).rejects.toMatchObject({ status, message: detail });
  });

  it("공유 사진은 카드 순서대로 파일 이름과 형식을 유지한다", async () => {
    fetchMock.mockResolvedValueOnce(new Response("one", { headers: { "Content-Type": "image/png" } }))
      .mockResolvedValueOnce(new Response("two", { headers: { "Content-Type": "image/jpeg" } }));
    const files = await contentRepository.shareImages(["https://example.invalid/1", "https://example.invalid/2"]);
    expect(files.map(f => [f.name, f.type])).toEqual([["adcheck-01.jpg", "image/png"], ["adcheck-02.jpg", "image/jpeg"]]);
    expect(await Promise.all(files.map(f => f.text()))).toEqual(["one", "two"]);
  });

  it("공유 사진 하나라도 받지 못하면 실패를 알린다", async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 403 }));
    await expect(contentRepository.shareImages(["https://example.invalid/expired"])).rejects.toThrow("403");
  });

  it("서버에 닿지 못하면 한국어 오류로 바꾼다", async () => {
    fetchMock.mockRejectedValue(new TypeError("Failed to fetch"));
    await expect(brandRepository.list()).rejects.toBeInstanceOf(OfflineError);
  });

  it("내려받기는 인증을 붙이고 지정한 파일 이름으로 저장한다", async () => {
    fetchMock.mockResolvedValue(new Response("zip"));
    const click = vi.fn();
    const link = { href: "", download: "", click };
    vi.stubGlobal("document", { createElement: vi.fn(() => link) });
    const create = vi.spyOn(URL, "createObjectURL").mockReturnValue("blob:test");
    const revoke = vi.spyOn(URL, "revokeObjectURL").mockImplementation(() => {});
    try {
      await contentRepository.download("c", "광고.zip");
      expect(fetchMock).toHaveBeenCalledWith("http://localhost:8080/api/contents/c/download", {
        headers: { Authorization: "Bearer test-token" },
      });
      expect(link).toMatchObject({ href: "blob:test", download: "광고.zip" });
      expect(click).toHaveBeenCalledOnce();
      expect(revoke).toHaveBeenCalledWith("blob:test");
    } finally {
      create.mockRestore(); revoke.mockRestore();
    }
  });
});


it("AI 계정 조회·WEB 연결 시작·해제는 로그인 헤더와 정해진 API를 쓴다", async () => {
  const connection = { provider: "OPENROUTER", status: "CONNECTED", keyLast4: "abcd" };
  fetchMock.mockResolvedValueOnce(json([connection])).mockResolvedValueOnce(json({ url: "https://example.invalid/auth" }))
    .mockResolvedValueOnce(new Response(null, { status: 204 }));
  await expect(accountRepository.aiConnections()).resolves.toEqual([connection]);
  await expect(accountRepository.connectAi()).resolves.toEqual({ url: "https://example.invalid/auth" });
  await expect(accountRepository.disconnectAi()).resolves.toBeUndefined();
  const requests = fetchMock.mock.calls.map(call => call[0] as Request);
  expect(requests.map(r => [r.method, new URL(r.url).pathname + new URL(r.url).search])).toEqual([
    ["GET", "/api/ai-connections"], ["POST", "/api/ai-connections/openrouter/connect?returnTo=WEB"],
    ["DELETE", "/api/ai-connections/openrouter"],
  ]);
  expect(requests.every(r => r.headers.get("Authorization") === "Bearer test-token")).toBe(true);
});
