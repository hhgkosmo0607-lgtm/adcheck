import { api, unwrap, uploadFile } from "../http/api";
import type { ProductRepository } from "@/application/product/ports";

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
};
