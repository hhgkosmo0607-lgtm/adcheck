"use client";

import createClient, { type Middleware } from "openapi-fetch";
import type { paths } from "@/api/schema";
import { API_URL, getSession, refreshSession, signOut } from "../auth/auth";
import { request, toOffline } from "./http";
import { preparePhoto } from "./photo-upload";

import { ApiError } from "@/application/shared/api-error";

const auth: Middleware = {
  async onRequest({ request }) {
    const session = await getSession();
    if (session) request.headers.set("Authorization", `Bearer ${session.token}`);
    return request;
  },
  // 토큰이 막 만료돼 401이면 새 토큰을 받아 한 번 더 보낸다 (본문 없는 요청만 다시 보낼 수 있다)
  async onResponse({ request, response }) {
    if (response.status !== 401 || !["GET", "HEAD", "DELETE"].includes(request.method)) return response;
    if (!(await refreshSession())) return response;
    const session = await getSession();
    if (!session) return response;
    const headers = new Headers(request.headers);
    headers.set("Authorization", `Bearer ${session.token}`);
    return fetch(new Request(request, { headers }));
  },
};

export const api = createClient<paths>({ baseUrl: API_URL });
api.use(auth);

/** openapi-fetch 결과에서 data를 꺼내고, 실패면 ApiError를 던진다. */
export async function unwrap<T>(
  call: Promise<{ data?: T; error?: unknown; response: Response }>,
): Promise<T> {
  let result: { data?: T; error?: unknown; response: Response };
  try {
    result = await call;
  } catch (e) {
    throw toOffline(e);
  }
  const { data, error, response } = result;
  if (!response.ok) {
    const detail =
      error && typeof error === "object" && "detail" in error ? String((error as { detail: unknown }).detail) : null;
    if (response.status === 401) {
      // 새 토큰을 받을 수 있으면 로그인은 살아 있다: 로그아웃시키지 않고 다시 눌러 달라고만 한다
      if (await refreshSession()) throw new ApiError("로그인 정보를 새로 받았어요. 한 번 더 눌러주세요", 401);
      await sessionExpired();
      throw new ApiError("로그인이 필요합니다", 401);
    }
    throw new ApiError(detail ?? `요청에 실패했습니다 (${response.status})`, response.status, error);
  }
  return data as T;
}

/** 로그인이 만료됐으면 세션을 지우고 로그인 화면으로. 로그인하면 보던 화면으로 돌아온다. */
async function sessionExpired() {
  if (typeof window === "undefined" || window.location.pathname.startsWith("/login")) return;
  await signOut();
  // 컴포넌트 밖(fetch 래퍼)이라 router를 쓸 수 없고, 화면 상태도 비워야 하므로 전체 이동
  // eslint-disable-next-line @next/next/no-location-assign-relative-destination
  window.location.assign(`/login?next=${encodeURIComponent(window.location.pathname + window.location.search)}`);
}

/** 로그인 헤더가 필요한 파일 받기 (zip 다운로드 등) */
export async function download(path: string, filename: string): Promise<void> {
  const session = await getSession();
  const res = await request(`${API_URL}${path}`, {
    headers: session ? { Authorization: `Bearer ${session.token}` } : {},
  });
  if (!res.ok) throw new ApiError("다운로드에 실패했습니다", res.status);
  const url = URL.createObjectURL(await res.blob());
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}

/**
 * multipart로 보낸다. 토큰이 막 만료돼 401이면 새 토큰을 받아 한 번 더 보낸다.
 * 그래도 401이면 로그인 화면으로 보낸다.
 */
async function postForm<T>(path: string, form: () => FormData): Promise<T> {
  const send = async () => {
    const session = await getSession();
    return request(`${API_URL}${path}`, {
      method: "POST",
      headers: session ? { Authorization: `Bearer ${session.token}` } : {},
      body: form(),
    });
  };
  let res = await send();
  if (res.status === 401 && (await refreshSession())) res = await send();
  if (res.status === 401) {
    await sessionExpired();
    throw new ApiError("로그인이 필요합니다", 401);
  }
  const body = await res.json().catch(() => null);
  if (!res.ok) throw new ApiError(body?.detail ?? "올리지 못했어요. 잠시 뒤 다시 해 주세요", res.status, body);
  return body as T;
}

/** 문서 올리기 (multipart). 사진과 달리 줄이거나 바꾸지 않고 그대로 보낸다. */
export function uploadRaw<T>(path: string, file: File): Promise<T> {
  return postForm(path, () => {
    const form = new FormData();
    form.append("file", file);
    return form;
  });
}

/** 파일 올리기 (multipart). 사진·로고. 서버가 돌려준 JSON을 그대로 돌려준다. */
export async function uploadFile<T>(path: string, file: File, fields: Record<string, string> = {}): Promise<T> {
  const photo = await preparePhoto(file);
  return postForm(path, () => {
    const form = new FormData();
    form.append("file", photo);
    for (const [k, v] of Object.entries(fields)) form.append(k, v);
    return form;
  });
}
