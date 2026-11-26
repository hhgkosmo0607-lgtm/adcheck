import { API_URL, getSession } from "../auth/auth";
import { request } from "../http/http";
import { ApiError } from "@/application/shared/api-error";
import { api, unwrap, uploadFile } from "../http/api";
import type { BrandRepository } from "@/application/brand/ports";

export const brandRepository: BrandRepository = {
  remove: (params) => unwrap(api.DELETE("/api/brands/{id}", { params: { path: params } })), 
  async instagram(brandId) {
    const session = await getSession();
    const res = await request(`${API_URL}/api/brands/${brandId}/instagram`, {
      headers: session ? { Authorization: `Bearer ${session.token}` } : {},
    });
    if (res.status === 204) return null;
    if (!res.ok) throw new ApiError("인스타 연결 정보를 불러오지 못했습니다", res.status);
    return res.json();
  },
  async uploadLogo(brandId, file) { await uploadFile(`/api/brands/${brandId}/logo`, file); },
  uploadTopicPhoto: (brandId, file) => uploadFile(`/api/brands/${brandId}/topic-photos`, file),
  create: (body) => unwrap(api.POST("/api/brands", { body })),
  connectInstagram: (params) => unwrap(api.POST("/api/brands/{brandId}/instagram/connect", { params: { path: params } })),
  setInstagramNature: (params, body) => unwrap(api.PUT("/api/brands/{brandId}/instagram/nature", { params: { path: params }, body })),
  setAutoPublish: (params, body) => unwrap(api.PUT("/api/brands/{brandId}/instagram/auto-publish", { params: { path: params }, body })),
  disconnectInstagram: (params) => unwrap(api.DELETE("/api/brands/{brandId}/instagram", { params: { path: params } })),
  removeLogo: (params) => unwrap(api.DELETE("/api/brands/{id}/logo", { params: { path: params } })),
  list: () => unwrap(api.GET("/api/brands")),
  get: (params) => unwrap(api.GET("/api/brands/{id}", { params: { path: params } })),
  update: (params, body) => unwrap(api.PUT("/api/brands/{id}", { params: { path: params }, body })),
};
