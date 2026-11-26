import type { AdExtras } from "./mixed-flow";
import type { CreativeChoice } from "./creative-choice";
import { isMixed, isPhotoOnly, minimumCards } from "./composition";
import { optionsBody } from "./options";
import type { AdMode, AdOptions, Genre, Goal, LookValue, Template } from "./types";

/** 화면에서 고른 값을 기존 제작 요청 본문으로 바꾼다. */
export function buildAdRequest(v: {
  brandId: string; mode: AdMode; topic: string; content: string; productIds: string[];
  photoIds: string[]; keyFact?: string; goal: Goal; template: Template; genre: Genre;
  text: string; count: number | null; target: string; look: LookValue; options: AdOptions; creativeChoice?: CreativeChoice | null; extras?: AdExtras;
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
    look: { cardStyle: v.look.cardStyle ?? "AUTO", color: v.look.color || undefined, honorific: v.look.honorific, emoji: v.look.emoji, ...optionsBody(v.options), ...(v.creativeChoice ? { creativeChoice: v.creativeChoice } : {}), ...(isMixed(v.template) && v.extras ? { extras: v.extras } : {}) },
  };
}
