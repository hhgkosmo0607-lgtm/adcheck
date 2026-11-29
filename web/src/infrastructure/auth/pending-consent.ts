import type { ConsentInput, PendingConsentStore } from "@/application/auth/consent";

const PENDING_KEY = "adcheck.pending-consent";

export const pendingConsent: PendingConsentStore = {
  remember(consent) {
    try {
      localStorage.setItem(PENDING_KEY, JSON.stringify(consent));
    } catch {
      // 저장이 막혀 있으면 첫 로그인 때 동의를 다시 받는다
    }
  },
  take() {
    try {
      const raw = localStorage.getItem(PENDING_KEY);
      localStorage.removeItem(PENDING_KEY);
      if (!raw) return null;
      const value: unknown = JSON.parse(raw);
      if (!value || typeof value !== "object") return null;
      const c = value as Record<string, unknown>;
      if (!["terms", "privacy", "age14", "marketing"].every((key) => typeof c[key] === "boolean")) return null;
      return c as ConsentInput;
    } catch {
      return null;
    }
  },
};
