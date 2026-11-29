import type { AdExtras } from "./mixed-flow";
import type { CreativeChoice } from "./creative-choice";
import { isMixed, isPhotoOnly, minimumCards } from "./composition";
import { optionsBody } from "./options";
import type { AdMode, AdOptions, Genre, Goal, LookValue, Template } from "./types";

/** 화면에서 고른 값을 기존 제작 요청 본문으로 바꾼다. */
/**
 * 만들기에서 고른 사실 번호를 보낼지: 그 제품 하나로 만드는 광고일 때만 보낸다.
 * 다른 제품을 고르거나 주제 정보글이면 보내지 않는다 (확정 사실을 모두 쓴다).
 */
export function chosenFactCodes(mode: AdMode, productIds: readonly string[], initialProductId: string | null, codes: readonly string[]): string[] | undefined {
  if (codes.length === 0 || mode !== "PRODUCTS" || !initialProductId) return undefined;
  return productIds.length === 1 && productIds[0] === initialProductId ? [...codes] : undefined;
}

export function buildAdRequest(v: {
  brandId: string; mode: AdMode; topic: string; content: string; productIds: string[];
  photoIds: string[]; keyFact?: string; goal: Goal; template: Template; genre: Genre;
  text: string; count: number | null; target: string; look: LookValue; options: AdOptions; creativeChoice?: CreativeChoice | null; extras?: AdExtras;
  factCodes?: string[];
}) {
  return {
    brandId: v.brandId,
    subject: { mode: v.mode, topic: v.mode === "TOPIC" ? v.topic.trim() : undefined,
      content: v.mode === "TOPIC" ? v.content.trim() : undefined, productIds: v.productIds,
      photoIds: v.mode === "TOPIC" ? v.photoIds : [] },
    keyFactId: v.mode === "PRODUCTS" && v.keyFact ? `${v.productIds.length > 1 ? "p1_" : ""}${v.keyFact}` : undefined,
    goal: v.goal, template: v.template, genre: v.genre, text: v.text.trim() || undefined,
    cardCount: v.count === null || isPhotoOnly(v.template) ? undefined : Math.max(v.count, minimumCards(v.template, v.mode, v.productIds.length)),
    target: v.target.trim(), tone: v.look.tone,
    factCodes: v.factCodes && v.factCodes.length > 0 ? v.factCodes : undefined,
    look: { cardStyle: v.look.cardStyle ?? "AUTO", color: v.look.color || undefined, honorific: v.look.honorific, emoji: v.look.emoji, ...optionsBody(v.options), ...(v.creativeChoice ? { creativeChoice: v.creativeChoice } : {}), ...(isMixed(v.template) && v.extras ? { extras: v.extras } : {}) },
  };
}
