import { api, unwrap, uploadFile, uploadRaw } from "../http/api";
import type { ProductRepository } from "@/application/product/ports";
import { readReview } from "@/domain/check/check";
import { readDocuments } from "@/domain/product/documents";
import { readClashes, readFact } from "@/domain/product/facts";
import type { RawFact } from "@/domain/product/store-types";

// 내 저장소 API(docs/store-flow.md 6장)는 아직 생성 규격(api/schema.d.ts)에 없다. 같은 클라이언트(로그인 헤더·401 갱신·오류 처리)를
// 쓰되 경로만 글자로 넘긴다. 백엔드 규격이 나오면 이 느슨한 타입을 지우고 api를 바로 쓴다.
type Init = { params?: { path?: Record<string, string> }; body?: unknown };
type Call = <T>(path: string, init?: Init) => Promise<{ data?: T; error?: unknown; response: Response }>;
const loose = api as unknown as Record<"GET" | "POST" | "DELETE", Call>;

export const productRepository: ProductRepository = {
  uploadPhoto: (productId, file) => uploadFile(`/api/products/${productId}/photos`, file),
  get: (params) => unwrap(api.GET("/api/products/{id}", { params: { path: params } })),
  suggestReviews: async (params) => (await unwrap(api.POST("/api/products/{id}/review-suggestions", { params: { path: params } })))
    .flatMap(r => r.quote && r.sourceUrl ? [{ quote: r.quote, sourceUrl: r.sourceUrl }] : []),
  suggestSpecs: (params) => unwrap(api.POST("/api/products/{id}/spec-suggestions", { params: { path: params } })),
  suggestFacts: (params) => unwrap(api.POST("/api/products/{id}/fact-suggestions", { params: { path: params } })),
  addFact: (params, body) => unwrap(api.POST("/api/products/{id}/facts", { params: { path: params }, body })),
  list: (params) => unwrap(api.GET("/api/brands/{brandId}/products", { params: { path: params } })),
  updateFact: (params, body) => unwrap(api.PUT("/api/products/{id}/facts/{factId}", { params: { path: params }, body })),
  removeFact: (params) => unwrap(api.DELETE("/api/products/{id}/facts/{factId}", { params: { path: params } })),
  findPhotos: (params, body) => unwrap(api.POST("/api/products/{id}/photo-candidates", { params: { path: params }, body })),
  importPhotos: (params, body) => unwrap(api.POST("/api/products/{id}/photo-import", { params: { path: params }, body })),
  reorderPhotos: (params, body) => unwrap(api.PUT("/api/products/{id}/photos/order", { params: { path: params }, body })),
  removePhoto: (params) => unwrap(api.DELETE("/api/products/{id}/photos/{photoId}", { params: { path: params } })),
  create: (params, body) => unwrap(api.POST("/api/brands/{brandId}/products", { params: { path: params }, body })),
  remove: (params) => unwrap(api.DELETE("/api/products/{id}", { params: { path: params } })),
  update: (params, body) => unwrap(api.PUT("/api/products/{id}", { params: { path: params }, body })),
  setSpecs: (params, body) => unwrap(api.PUT("/api/products/{id}/specs", { params: { path: params }, body })),
  confirmFact: async ({ factId, keepBoth }) => readFact(await unwrap(api.POST("/api/facts/{factId}/confirm", {
    params: { path: { factId }, query: keepBoth ? { keepBoth } : undefined },
  }))),
  factClashes: async (params) => readClashes(await unwrap(loose.GET<unknown>("/api/products/{id}/fact-clashes", { params: { path: params } }))),
  adoptFact: async (params, body) => {
    const r = await unwrap(loose.POST<{ adopted?: RawFact; retired?: RawFact }>("/api/facts/{factId}/adopt", { params: { path: params }, body }));
    return { adopted: readFact(r?.adopted), retired: readFact(r?.retired) };
  },
  restoreFact: async (params) => readFact(await unwrap(loose.POST<RawFact>("/api/facts/{factId}/restore", { params: { path: params } }))),
  uploadDocument: (productId, file) => uploadRaw(`/api/products/${productId}/documents`, file),
  documents: async (params) => readDocuments(await unwrap(loose.GET<unknown>("/api/products/{id}/documents", { params: { path: params } }))),
  uploadBrandDocument: (brandId, file) => uploadRaw(`/api/brands/${brandId}/documents`, file),
  brandDocuments: async (params) => readDocuments(await unwrap(loose.GET<unknown>("/api/brands/{brandId}/documents", { params: { path: params } }))),
  removeDocument: (params) => unwrap(loose.DELETE<void>("/api/documents/{id}", { params: { path: params } })),
  reviewText: async (params, body) => readReview(await unwrap(loose.POST<unknown>("/api/products/{id}/text-reviews", { params: { path: params }, body }))),
};
