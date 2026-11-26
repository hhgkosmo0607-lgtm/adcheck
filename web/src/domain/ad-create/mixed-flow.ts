import { chooseCreative, evidenceError, type CreativeEvidence, type EvidenceProduct } from "./creative-choice";

export const MIXED_PHOTO_CARD_MIN_PHOTOS = 3;

export type AdExtras = Pick<CreativeEvidence, "review" | "offer">;

/** 후기·혜택은 기존 자료 검사로 각각 확인한다. 두 자료를 함께 넣을 수 있다. */
export function extrasError(extras: AdExtras, products: EvidenceProduct[], today?: string): string | null {
  const date = today ?? new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul" }).format(new Date());
  for (const [key, direction] of [["review", "REVIEW"], ["offer", "OFFER"]] as const) {
    if (!extras[key]) continue;
    const problem = evidenceError({ ...chooseCreative(direction), evidence: { [key]: extras[key] } }, products, "PRODUCTS", date);
    if (problem) return problem;
  }
  return null;
}

// 특징 3 → 상세 정보 → 사진 → 특징 2 → 생활 장면 → 후기 순서로 뺀다.
const REMOVAL_ORDER = [["BENEFIT", 3], ["SPEC", 1], ["PHOTO", 1], ["BENEFIT", 2], ["SCENE", 1], ["QUOTE", 1]] as const;

const ADDABLE = [
  { role: "BENEFIT", label: "특징", how: "특징을 더 고르면 최대 3장까지" },
  { role: "PHOTO", label: "사진", how: `제품 사진을 ${MIXED_PHOTO_CARD_MIN_PHOTOS}장 이상 올리면 글 없는 사진 카드가 들어가요` },
  { role: "SCENE", label: "생활 장면", how: "제품을 쓰는 모습 사진을 올리면 들어가요" },
  { role: "SPEC", label: "상세 정보", how: "제품 상세 정보(용량·소재 등)를 적으면 표로 들어가요" },
  { role: "QUOTE", label: "후기", how: "후기를 넣으면 들어가요" },
  { role: "TERMS", label: "혜택", how: "혜택을 넣으면 마지막 카드가 혜택 카드로 바뀌어요" },
];

/** 서버 혼합형과 같은 순서. 특징은 1~3장, 나머지는 제공 자료가 있을 때만. 상세 정보는 제품에 적은 줄이 있을 때만. */
export function mixedFlow(facts: number, hasScene: boolean, hasSpecs: boolean, extras: AdExtras, photoCount: number, count?: number | null) {
  const benefits = Math.min(3, Math.max(0, facts));
  const cards = [
    { role: "COVER", label: "표지", count: 1, reason: "제품 소개" },
    { role: "BENEFIT", label: "특징", count: benefits, reason: benefits ? `확인한 특징 ${benefits}개` : "특징과 근거가 없어 이 내용은 광고에 안 나와요" },
    { role: "PHOTO", label: "사진", count: Number(photoCount >= MIXED_PHOTO_CARD_MIN_PHOTOS), reason: photoCount >= MIXED_PHOTO_CARD_MIN_PHOTOS ? `제품 사진 ${MIXED_PHOTO_CARD_MIN_PHOTOS}장 이상` : `사진이 ${MIXED_PHOTO_CARD_MIN_PHOTOS}장 이상이면 글 없는 사진 카드가 들어가요` },
    { role: "SCENE", label: "생활 장면", count: Number(hasScene), reason: hasScene ? "사용 장면 사진 있음" : "사용 장면 사진이 없어 이 내용은 광고에 안 나와요" },
    { role: "SPEC", label: "상세 정보", count: Number(hasSpecs), reason: hasSpecs ? "입력한 상세 정보를 그대로 표로" : "상세 정보가 없어 상세 카드는 빠져요" },
    { role: "QUOTE", label: "후기", count: Number(!!extras.review), reason: extras.review ? "입력한 후기 자료 (사용 확인 필요)" : "후기 자료가 없어 이 내용은 광고에 안 나와요" },
    { role: "TERMS", label: "혜택", count: Number(!!extras.offer), reason: extras.offer ? "입력한 혜택 자료 (판매 조건 확인 필요)" : "혜택 자료가 없어 구매 안내로 대신해요" },
    { role: "CTA", label: "구매 안내", count: Number(!extras.offer), reason: extras.offer ? "혜택 카드로 대신해요" : "혜택 자료 없음" },
  ];
  const available = cards.map(card => ({ ...card }));
  const max = cards.reduce((sum, card) => sum + card.count, 0);
  const min = 3;
  const selected = count == null ? max : Math.min(max, Math.max(min, count));
  let remaining = max;
  for (const [role, occurrence] of REMOVAL_ORDER) {
    if (remaining <= selected) break;
    const card = cards.find(card => card.role === role)!;
    if (card.count < occurrence) continue;
    card.count--;
    card.reason = "고른 장수에 맞춰 뺐어요";
    remaining--;
  }
  const sequence = [["COVER", 1], ["BENEFIT", 1], ["PHOTO", 1], ["BENEFIT", 2], ["SCENE", 1], ["BENEFIT", 3], ["SPEC", 1], ["QUOTE", 1], ["TERMS", 1], ["CTA", 1]] as const;
  const order = sequence.flatMap(([role, occurrence]) => {
    const card = cards.find(card => card.role === role)!;
    return card.count >= occurrence ? [{ role, label: card.label }] : [];
  });
  const addable = ADDABLE.filter(item => {
    const card = available.find(card => card.role === item.role)!;
    return card.count < (item.role === "BENEFIT" ? 3 : 1);
  });
  const trimmed = available.flatMap(card => Array.from(
    { length: card.count - cards.find(selected => selected.role === card.role)!.count },
    () => ({ role: card.role, label: card.label }),
  ));
  return { cards, min, max, count: selected, order, addable, trimmed };
}
