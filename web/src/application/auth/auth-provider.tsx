"use client";

import { createContext, useCallback, useContext, useEffect, useState } from "react";
import type { AuthGateway, Session } from "./ports";

type AuthState = {
  gateway: AuthGateway;
  session: Session | null;
  loading: boolean;
  refresh: () => Promise<void>;
  signOut: () => Promise<void>;
};

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ gateway, children }: { gateway: AuthGateway; children: React.ReactNode }) {
  const [session, setSession] = useState<Session | null>(null);
  const [loading, setLoading] = useState(true);

  const refresh = useCallback(async () => {
    setSession(await gateway.getSession());
    setLoading(false);
  }, [gateway]);

  useEffect(() => {
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 브라우저 저장소의 로그인 상태를 처음 한 번 읽는다
    void refresh();
  }, [refresh]);

  const signOut = useCallback(async () => {
    await gateway.signOut();
    setSession(null);
  }, [gateway]);

  return <AuthContext.Provider value={{ gateway, session, loading, refresh, signOut }}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("AuthProvider 밖에서 useAuth를 썼습니다");
  return ctx;
}
