"use client";

import { createClient, type SupabaseClient } from "@supabase/supabase-js";
import { request } from "../http/http";

/**
 * 로그인. Supabase 설정이 있으면 Supabase Auth(이메일 로그인)를,
 * 없으면 로컬 개발용 가짜 로그인(백엔드 dev 프로필)을 쓴다.
 */
const SUPABASE_URL = process.env.NEXT_PUBLIC_SUPABASE_URL;
const SUPABASE_ANON_KEY = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY;
export const API_URL = process.env.NEXT_PUBLIC_API_URL ?? "http://localhost:8080";

export const authMode: "supabase" | "dev" = SUPABASE_URL && SUPABASE_ANON_KEY ? "supabase" : "dev";

const REMEMBER_KEY = "briefly.remember";

/**
 * 자동 로그인. 켜면(기본) 브라우저를 닫았다 열어도 로그인이 유지되고(localStorage),
 * 끄면 브라우저를 닫을 때 로그아웃된다(sessionStorage). 공용 컴퓨터에서 끄도록 로그인 화면에서 고른다.
 */
export function rememberLogin(): boolean {
  try {
    return localStorage.getItem(REMEMBER_KEY) !== "0";
  } catch {
    return true;
  }
}

export function setRememberLogin(on: boolean) {
  try {
    localStorage.setItem(REMEMBER_KEY, on ? "1" : "0");
  } catch {
    // 저장이 막혀 있으면 기본(유지)대로
  }
}

const SAVED_EMAIL_KEY = "briefly.saved-email";

/** 아이디 저장: 저장해 둔 이메일 (없으면 빈 글자). 비밀번호는 저장하지 않는다 */
export function savedEmail(): string {
  try {
    return localStorage.getItem(SAVED_EMAIL_KEY) ?? "";
  } catch {
    return "";
  }
}

/** 아이디 저장을 켜면 이메일을 기억하고, 끄면 지운다 */
export function setSavedEmail(email: string | null) {
  try {
    if (email) localStorage.setItem(SAVED_EMAIL_KEY, email);
    else localStorage.removeItem(SAVED_EMAIL_KEY);
  } catch {
    // 저장이 막혀 있으면 다음에 다시 적으면 된다
  }
}

/** 로그인 정보를 자동 로그인 여부에 따라 localStorage 또는 sessionStorage에 둔다. 읽을 때는 둘 다 본다. */
const sessionStore = {
  getItem(key: string): string | null {
    try {
      const [main, other] = rememberLogin() ? [localStorage, sessionStorage] : [sessionStorage, localStorage];
      return main.getItem(key) ?? other.getItem(key);
    } catch {
      return null;
    }
  },
  setItem(key: string, value: string) {
    try {
      const [main, other] = rememberLogin() ? [localStorage, sessionStorage] : [sessionStorage, localStorage];
      main.setItem(key, value);
      other.removeItem(key);
    } catch {
      // 저장이 막힌 브라우저: 이번 화면에서만 로그인 유지
    }
  },
  removeItem(key: string) {
    try {
      localStorage.removeItem(key);
      sessionStorage.removeItem(key);
    } catch {
      // 무시
    }
  },
};

let supabase: SupabaseClient | null = null;
function sb(): SupabaseClient {
  if (!supabase) {
    supabase = createClient(SUPABASE_URL!, SUPABASE_ANON_KEY!, {
      auth: { storage: sessionStore, persistSession: true, autoRefreshToken: true },
    });
  }
  return supabase;
}

const DEV_KEY = "briefly.dev.session";

import type { Session } from "@/application/auth/ports";

export async function getSession(): Promise<Session | null> {
  if (authMode === "supabase") {
    const { data } = await sb().auth.getSession();
    const s = data.session;
    return s ? { token: s.access_token, email: s.user.email ?? "" } : null;
  }
  try {
    const raw = sessionStore.getItem(DEV_KEY);
    return raw ? (JSON.parse(raw) as Session) : null;
  } catch {
    return null;
  }
}

/**
 * 로그인 토큰을 새로 받는다. 토큰이 막 만료돼 서버가 401을 줬을 때 바로 로그아웃시키지 않으려고 쓴다.
 * @returns 새 토큰을 받았으면 true (로그인 유지), 아니면 false (다시 로그인해야 함)
 */
export async function refreshSession(): Promise<boolean> {
  if (authMode !== "supabase") return false;
  try {
    const { data, error } = await sb().auth.refreshSession();
    return !error && !!data.session;
  } catch {
    return false;
  }
}

export async function signIn(email: string, password: string): Promise<void> {
  if (authMode === "supabase") {
    const { error } = await sb().auth.signInWithPassword({ email, password });
    if (error) throw new Error(koreanAuthError(error.message));
    return;
  }
  const res = await request(`${API_URL}/api/public/dev/login`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email }),
  });
  if (!res.ok) throw new Error("개발용 로그인에 실패했습니다. 백엔드(bootTestRun)가 켜져 있는지 확인해주세요");
  const body = (await res.json()) as { accessToken: string };
  sessionStore.setItem(DEV_KEY, JSON.stringify({ token: body.accessToken, email }));
}

/** @returns 이메일 확인이 필요하면 true */
export async function signUp(email: string, password: string): Promise<boolean> {
  if (authMode === "supabase") {
    const { data, error } = await sb().auth.signUp({ email, password });
    if (error) throw new Error(koreanAuthError(error.message));
    return !data.session;
  }
  await signIn(email, password);
  return false;
}

export async function signOut(): Promise<void> {
  if (authMode === "supabase") await sb().auth.signOut();
  else sessionStore.removeItem(DEV_KEY);
}

function koreanAuthError(message: string): string {
  if (/invalid login credentials/i.test(message)) return "이메일 또는 비밀번호가 맞지 않습니다";
  if (/email not confirmed/i.test(message)) return "이메일 인증을 먼저 완료해주세요";
  if (/already registered/i.test(message)) return "이미 가입된 이메일입니다";
  if (/password/i.test(message)) return "비밀번호는 6자 이상이어야 합니다";
  return message;
}
