import { api, unwrap } from "../http/api";
import type { AccountRepository } from "@/application/account/ports";

export const accountRepository: AccountRepository = {
  aiConnections: () => unwrap(api.GET("/api/ai-connections")),
  connectAi: () => unwrap(api.POST("/api/ai-connections/openrouter/connect", { params: { query: { returnTo: "WEB" } } })),
  disconnectAi: () => unwrap(api.DELETE("/api/ai-connections/openrouter")),
  saveConsent: (body) => unwrap(api.POST("/api/me/consents", { body })),
  consents: () => unwrap(api.GET("/api/me/consents")),
  deleteAccount: (body) => unwrap(api.POST("/api/me/delete", { body })),
  credits: () => unwrap(api.GET("/api/me/credits")),
};
