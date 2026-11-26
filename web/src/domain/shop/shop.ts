// 가게(서버의 브랜드). 화면에서는 "가게"라고 부르고, 계정에 없으면 "내 가게"를 하나 만들어 쓴다.
// 손으로 적은 칸(requiredNotices): 백엔드 규격이 나오면 생성 타입으로 바꾼다. 근거: docs/store-flow.md 4·6장.

export const DEFAULT_SHOP_NAME = "내 가게";
export const NOTICE_MAX = 10;
export const NOTICE_LENGTH = 100;

/** 처음 만드는 가게의 기본값 (기존 브랜드 만들기 API의 본문) */
export function defaultShopInput() {
  return { name: DEFAULT_SHOP_NAME, tone: { honorific: true, emoji: false, personality: "친근함" }, category: "GENERAL" as const };
}

/** 지금 가게: 마지막에 고른 가게 → 없으면 첫 가게. 가게가 없으면 null */
export function currentShopId(shops: readonly { id?: string | null }[], lastId: string | null | undefined): string | null {
  if (lastId && shops.some(s => s.id === lastId)) return lastId;
  return shops[0]?.id ?? null;
}

/** 가게가 둘 이상일 때만 고르는 칸을 보인다 */
export function needsShopChoice(shops: readonly unknown[]): boolean {
  return shops.length > 1;
}

/** 필수 고지 읽기. 서버가 아직 칸을 주지 않거나 null이면 빈 목록 */
export function noticesOf(shop: unknown): string[] {
  const raw = (shop as { requiredNotices?: unknown } | null | undefined)?.requiredNotices;
  return Array.isArray(raw) ? cleanNotices(raw.filter((v): v is string => typeof v === "string")) : [];
}

/** 서버가 필수 고지 칸을 알고 있는지 (응답에 칸이 있는지). 모르면 저장해도 남지 않는다 */
export function savesNotices(shop: unknown): boolean {
  return Array.isArray((shop as { requiredNotices?: unknown } | null | undefined)?.requiredNotices);
}

/** 저장할 고지 줄: 앞뒤 빈칸을 떼고, 빈 줄·같은 줄을 뺀다 */
export function cleanNotices(lines: readonly string[]): string[] {
  const out: string[] = [];
  for (const line of lines) {
    const text = line.trim();
    if (text && !out.includes(text)) out.push(text);
  }
  return out.slice(0, NOTICE_MAX);
}

export function canAddNotice(lines: readonly string[]): boolean {
  return lines.length < NOTICE_MAX;
}

/** 쓰지 않을 표현: 쉼표·줄바꿈으로 나눠 적은 글 → 목록 */
export function termsOf(text: string): string[] {
  return cleanNotices(text.split(/[,\n]/)).slice(0, 50);
}
