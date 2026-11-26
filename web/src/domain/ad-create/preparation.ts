import type { AdMode, Genre, Template } from "./types";
import { GENRE_TEMPLATE, resolveTemplate, usableTemplate } from "./composition";

type Detail = { facts?: { code?: string; evidence?: string }[] };
/** 현재 자료와 첫 강조 특징에 근거가 있는지 확인한다. */
export function adReady(mode: AdMode, topic: string, content: string, selectedIds: string[], details: Record<string, Detail>, keys: Record<string, string>): boolean {
  return (mode === "TOPIC" ? !!topic.trim() && !!content.trim() : selectedIds.length > 0)
    && selectedIds.every(id => details[id]?.facts?.some(f => f.evidence?.trim()))
    && (mode === "TOPIC" || !keys[selectedIds[0]] || !!details[selectedIds[0]]?.facts?.find(f => f.code === keys[selectedIds[0]])?.evidence?.trim());
}
export function maximumProducts(mode: AdMode): number { return mode === "TOPIC" ? 7 : 8; }
export function selectedTemplate(chosen: Template | null, genre: Genre | null, mode: AdMode, productCount: number): Template {
  return mode === "TOPIC" ? "INFO" : resolveTemplate(usableTemplate(chosen ?? (genre ? GENRE_TEMPLATE[genre] ?? "FASHION_LOOK" : "FASHION_LOOK"), mode, productCount, true) ?? "PRODUCT_INTRO", genre);
}
