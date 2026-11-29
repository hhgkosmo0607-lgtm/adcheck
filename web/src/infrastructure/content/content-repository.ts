import { api, unwrap, download } from "../http/api";
import type { ContentRepository } from "@/application/content/ports";

export const contentRepository: ContentRepository = {
  download: (contentId, filename) => download(`/api/contents/${contentId}/download`, filename),
  shareImages: (urls) => Promise.all(urls.map(async (u, i) => {
    const res = await fetch(u);
    if (!res.ok) throw new Error(String(res.status));
    const blob = await res.blob();
    return new File([blob], `adcheck-${String(i + 1).padStart(2, "0")}.jpg`, { type: blob.type || "image/jpeg" });
  })),
  edit: (params, body) => unwrap(api.POST("/api/contents/{id}/edit", { params: { path: params }, body })),
  rewrite: (params, body) => unwrap(api.POST("/api/contents/{id}/rewrite", { params: { path: params }, body })),
  photoChoices: (params) => unwrap(api.GET("/api/contents/{id}/photo-choices", { params: { path: params } })),
  changePhoto: (params, body) => unwrap(api.POST("/api/contents/{id}/photo", { params: { path: params }, body })),
  restore: (params) => unwrap(api.POST("/api/contents/{id}/restore", { params: { path: params } })),
  confirmKnowledge: (params) => unwrap(api.POST("/api/contents/{id}/confirm-knowledge", { params: { path: params } })),
  posts: (params) => unwrap(api.GET("/api/contents/{contentId}/posts", { params: { path: params } })),
  publish: (params, body) => unwrap(api.POST("/api/contents/{contentId}/publish", { params: { path: params }, body })),
};
