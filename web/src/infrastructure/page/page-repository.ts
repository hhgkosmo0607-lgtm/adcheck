import { api, unwrap } from "../http/api";
import type { PageRepository } from "@/application/page/ports";

// page API는 아직 생성 규격(api/schema.d.ts)에 없다. 같은 클라이언트(로그인 헤더·401 갱신·오류 처리)를
// 쓰되 경로만 글자로 넘긴다. 백엔드 규격이 나오면 이 느슨한 타입을 지우고 api를 바로 쓴다.
type Init = { params?: { path?: Record<string, string>; query?: Record<string, string> }; body?: unknown };
type Call = <T>(path: string, init?: Init) => Promise<{ data?: T; error?: unknown; response: Response }>;
const loose = api as unknown as Record<"GET" | "POST" | "PUT" | "PATCH" | "DELETE", Call>;

export const pageRepository: PageRepository = {
  create: (params, body) => unwrap(loose.POST("/api/products/{productId}/pages", { params: { path: params }, body })),
  list: (params) => unwrap(loose.GET("/api/products/{productId}/pages", { params: { path: params } })),
  get: (params) => unwrap(loose.GET("/api/pages/{id}", { params: { path: params } })),
  patchBlock: (params, body) => unwrap(loose.PATCH("/api/pages/{id}/blocks", { params: { path: params }, body })),
  reorderSections: (params, order) => unwrap(loose.PUT("/api/pages/{id}/sections/order", { params: { path: params }, body: { order } })),
  removeSection: ({ id, index }) =>
    unwrap(loose.DELETE("/api/pages/{id}/sections/{index}", { params: { path: { id, index: String(index) } } })),
  changeSectionPhoto: ({ id, index }, photoId) =>
    unwrap(loose.PUT("/api/pages/{id}/sections/{index}/photo", { params: { path: { id, index: String(index) } }, body: { photoId } })),
  anotherStockPhoto: ({ id, index }) =>
    unwrap(loose.POST("/api/pages/{id}/sections/{index}/stock-photo", { params: { path: { id, index: String(index) } } })),
  recheck: (params) => unwrap(loose.POST("/api/pages/{id}/check", { params: { path: params } })),
  retry: (params) => unwrap(loose.POST("/api/pages/{id}/retry", { params: { path: params } })),
  export: ({ id, format }) => unwrap(loose.GET("/api/pages/{id}/export", { params: { path: { id }, query: { format } } })),
  remove: (params) => unwrap(loose.DELETE("/api/pages/{id}", { params: { path: params } })),
  categories: () => unwrap(loose.GET("/api/pages/categories")),
};
