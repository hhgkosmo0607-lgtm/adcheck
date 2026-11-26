import type { BrandDefaults, LookValue, CardStyle } from "./types";

export const CARD_STYLES: { value: CardStyle; label: string; sample: string; color: string; font: string }[] = [
  { value: "AUTO", label: "자동", sample: "알아서", color: "#E9EDF2", font: "sans-serif" },
  { value: "CLEAN", label: "깔끔", sample: "여유롭게", color: "#EEF2F6", font: "sans-serif" },
  { value: "PREMIUM", label: "고급", sample: "깊이 있는", color: "#E6DED2", font: "serif" },
  { value: "BOLD", label: "강렬", sample: "시선 집중", color: "#FFE04B", font: "sans-serif" },
  { value: "CASUAL", label: "캐주얼", sample: "가볍게!", color: "#F6C9D8", font: "sans-serif" },
  { value: "EMOTIONAL", label: "감성", sample: "오늘의 순간", color: "#D6E3D7", font: "serif" },
];
export function rememberedStyle(value: string | undefined): CardStyle {
  return CARD_STYLES.find((s) => s.value === value)?.value ?? "AUTO";
}

export const PERSONALITIES = ["친근함", "차분함", "고급스러움", "발랄함", "전문적"];
export const SWATCHES = [
  { name: "남색", hex: "#1F2A44" },
  { name: "숲 초록", hex: "#5B6B4E" },
  { name: "카멜", hex: "#8B5E3C" },
  { name: "와인", hex: "#7A2E3A" },
  { name: "차콜", hex: "#2B2B2B" },
  { name: "보라", hex: "#4B3F72" },
];


/** 색 자동 (보낼 때는 color를 빼서 보낸다) */
export const AUTO_COLOR = "";

/** 말투는 지난번 광고에서 쓴 값(브랜드에 기억됨), 처음이면 친근한 존댓말. 색은 매번 사진에 맞춰 자동 */
export function defaultLook(brand: BrandDefaults | undefined): LookValue {
  return {
    tone: brand?.tone?.personality || "친근함",
    honorific: brand?.tone?.honorific ?? true,
    emoji: brand?.tone?.emoji ?? false,
    color: AUTO_COLOR,
    cardStyle: rememberedStyle(brand?.design?.cardStyle),
  };
}

export function lookSummary(v: LookValue): string {
  const color = v.color === AUTO_COLOR ? "색 자동" : (SWATCHES.find((s) => s.hex === v.color)?.name ?? v.color);
  return `${CARD_STYLES.find((s) => s.value === (v.cardStyle ?? "AUTO"))?.label} · ${v.tone} · ${v.honorific ? "존댓말" : "반말"}${v.emoji ? " · 이모지" : ""} · ${color}`;
}

/** 자동(빈 값)이거나 6자리 색 코드 */
export const validColor = (c: string) => c === AUTO_COLOR || /^#[0-9a-fA-F]{6}$/.test(c);
