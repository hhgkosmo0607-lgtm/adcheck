export const CAPTION_MAX = 2200;
export const HASHTAG_MAX = 5;
export const len = (s: string) => [...s].length;
export const key = (card: number, slot: string) => `${card}:${slot}`;

type CopyCard = {
  index?: number;
  slots?: { name?: string; text?: string }[];
  limits?: Record<string, number>;
};
type CopyContent = { cards?: CopyCard[]; caption?: string; hashtags?: string[] };

/** 문장 원문과 입력을 비교하고 길이 검사·저장할 차이를 계산한다. */
export function copyDraft(content: CopyContent, drafts: Record<string, string>, caption: string, tags: string) {
  const cards = content.cards ?? [];
  const original = (card: number, slot: string) =>
    cards.find((c) => c.index === card)?.slots?.find((s) => s.name === slot)?.text ?? "";
  const value = (card: number, slot: string) => drafts[key(card, slot)] ?? original(card, slot);
  const tagList = tags.split(/[\s,]+/).filter((t) => t && t !== "#");
  const changedSlots = Object.entries(drafts).filter(([k, v]) => {
    const [card, slot] = k.split(":");
    return v.trim() !== original(Number(card), slot);
  });
  const captionChanged = caption.trim() !== (content.caption ?? "");
  const tagsChanged = tagList.join(" ") !== (content.hashtags ?? []).join(" ");
  const dirty = changedSlots.length > 0 || captionChanged || tagsChanged;
  const overLimit =
    cards.some((c) => (c.slots ?? []).some((s) => len(value(c.index!, s.name!)) > (c.limits?.[s.name!] ?? Infinity))) ||
    len(caption) > CAPTION_MAX ||
    (tagsChanged && tagList.length > HASHTAG_MAX);

  const byCard = new Map<number, Record<string, string>>();
  for (const [k, v] of changedSlots) {
    const [card, slot] = k.split(":");
    const slots = byCard.get(Number(card)) ?? {};
    slots[slot] = v;
    byCard.set(Number(card), slots);
  }
  const changes = {
    cards: [...byCard].map(([index, slots]) => ({ index, slots })),
    caption: captionChanged ? caption : undefined,
    hashtags: tagsChanged ? tagList : undefined,
  };
  return { original, value, tagList, changedSlots, captionChanged, tagsChanged, dirty, overLimit, changes };
}
