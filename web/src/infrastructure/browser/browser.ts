import type { BrowserFeatures } from "@/application/shared/browser";

const LAST_BRAND_KEY = "adcheck.last-brand";
const KEEP_PREFIX = "adcheck.keep.";

export const browserFeatures: BrowserFeatures = {
  lastBrand() {
    try { return localStorage.getItem(LAST_BRAND_KEY); } catch { return null; }
  },
  rememberBrand(id) {
    try { localStorage.setItem(LAST_BRAND_KEY, id); } catch {
      // 저장이 막혀 있으면 다음에 첫 브랜드로 연다
    }
  },
  keep(key, value) {
    try {
      if (value === null) sessionStorage.removeItem(KEEP_PREFIX + key);
      else sessionStorage.setItem(KEEP_PREFIX + key, value);
    } catch {
      // 저장이 막혀 있으면 기억하지 않는다
    }
  },
  kept(key) {
    try { return sessionStorage.getItem(KEEP_PREFIX + key); } catch { return null; }
  },
  canShareFiles() {
    try {
      const probe = new File([new Blob(["x"], { type: "image/jpeg" })], "probe.jpg", { type: "image/jpeg" });
      return typeof navigator !== "undefined" && !!navigator.canShare && navigator.canShare({ files: [probe] });
    } catch { return false; }
  },
  async shareFiles(files, caption) {
    // 아이폰의 사용자 동작 유효 시간을 유지하려고 공유 전에 기다리지 않는다
    const copied = navigator.clipboard?.writeText(caption).then(() => true, () => false);
    try {
      await navigator.share({ files, title: "애드체크 광고 카드" });
      return (await copied) ? "copied" : "shared";
    } catch (err) {
      if (err instanceof DOMException && err.name === "AbortError") return "cancelled";
      throw err;
    }
  },
  navigate(url) { window.location.href = url; },
  confirm(message) { return window.confirm(message); },
  onKeyDown(listener) {
    window.addEventListener("keydown", listener);
    return () => window.removeEventListener("keydown", listener);
  },
  async copyText(text) {
    if (typeof text === "string") return navigator.clipboard.writeText(text);
    // 서버 응답을 기다린 뒤 복사하면 사파리가 누른 동작으로 보지 않는다: 약속째 넘긴다
    if (typeof ClipboardItem === "undefined") return navigator.clipboard.writeText(await text);
    await writeItem({ "text/plain": later(text, "text/plain") }, text);
  },
  async copyRich(html, plain) {
    if (typeof ClipboardItem === "undefined") { await html; return navigator.clipboard.writeText(plain); }
    await writeItem({
      "text/html": later(html, "text/html"),
      "text/plain": new Blob([plain], { type: "text/plain" }),
    }, html);
  },
  saveText(filename, content, type) {
    saveBlob(new Blob([content], { type: `${type};charset=utf-8` }), filename);
  },
  async saveUrl(url, filename) {
    // 읽지 못하면(CORS·끊김) 그대로 실패를 알린다: 부른 쪽이 몇 장이 안 됐는지 말해 준다
    const res = await fetch(url);
    if (!res.ok) throw new Error(`파일을 받지 못했습니다 (${res.status})`);
    saveBlob(await res.blob(), filename);
  },
};

/** 나중에 올 글을 Blob 약속으로. 복사가 먼저 실패해도 처리 안 된 거절이 남지 않게 한다 */
function later(text: Promise<string>, type: string): Promise<Blob> {
  const blob = text.then(t => new Blob([t], { type }));
  blob.catch(() => {});
  return blob;
}

async function writeItem(parts: Record<string, Blob | Promise<Blob>>, source: Promise<string>) {
  try {
    await navigator.clipboard.write([new ClipboardItem(parts)]);
  } catch (e) {
    // 서버가 거절해서 실패한 것이면 그 오류(409 등)를 그대로 알린다
    await source;
    throw e;
  }
}

function saveBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}
