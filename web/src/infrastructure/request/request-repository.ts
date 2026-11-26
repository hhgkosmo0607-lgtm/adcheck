import { api, unwrap } from "../http/api";
import type { RequestRepository } from "@/application/request/ports";

export const requestRepository: RequestRepository = {
  remove: (params) => unwrap(api.DELETE("/api/requests/{id}", { params: { path: params } })), 
  create: (body) => unwrap(api.POST("/api/requests", { body })),
  answer: (params, body) => unwrap(api.POST("/api/requests/{id}/answers", { params: { path: params }, body })),
  version: (params) => unwrap(api.GET("/api/requests/{id}/versions/{version}", { params: { path: params } })),
  regenerate: (params) => unwrap(api.POST("/api/requests/{id}/regenerate", { params: { path: params } })),
  versions: (params) => unwrap(api.GET("/api/requests/{id}/versions", { params: { path: params } })),
  list: () => unwrap(api.GET("/api/requests")),
  get: (params) => unwrap(api.GET("/api/requests/{id}", { params: { path: params } })),
};
