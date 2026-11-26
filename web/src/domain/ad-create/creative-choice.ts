import creativeRules from "./creative-rules.json";

/** 예시 방향과 광고별 자료. 외부 확인 완료를 뜻하지 않으며 사용자 확인을 받는다. */
export type CreativeDirection = "PHOTO" | "FEATURE" | "LIFESTYLE" | "COMPARISON" | "REVIEW" | "OFFER";
export type CreativePreference = "BIG_PHOTO" | "SHORT_COPY" | "COLOR" | "FLOW" | "TONE";
export type CreativeLayout = "PHOTO_FIRST" | "COPY_FIRST";
export type ComparisonItem = { productId: string; factId: string };
export type CreativeEvidence = {
  comparison?: { criterion: string; unit: string; checkedOn: string; items: ComparisonItem[]; confirmed: boolean };
  review?: { productId: string; quote: string; sourceUrl: string; approved: boolean };
  offer?: { productId: string; regularPrice?: number; salePrice?: number; startsOn: string; endsOn: string; conditions: string; sourceUrl: string; salesUrl: string; confirmed: boolean };
};
export type EvidenceProduct = { id: string; name: string; facts: { code: string; content: string; evidence?: string }[] };
export type CreativeChoice = { version: "choice-v2"; direction: CreativeDirection; preferences: CreativePreference[]; layout: CreativeLayout; evidence?: CreativeEvidence };

// JSON에서 읽은 문자열의 범위는 백엔드 계약 테스트가 함께 검사한다.
const DIRECTION_RULES = creativeRules.directions;
export const REVIEW_QUOTE_MAX = creativeRules.reviewQuoteMax;
export const COMPARISON_CRITERION_MAX = creativeRules.comparisonCriterionMax;
export const COMPARISON_UNIT_MAX = creativeRules.comparisonUnitMax;

export const CREATIVE_EXAMPLES = [
  { id: "PHOTO", name: "사진과 분위기가 먼저", description: "큰 사진과 짧은 문구로 제품의 분위기를 전해요." },
  { id: "FEATURE", name: "제품 특징을 또렷하게", description: "확인된 특징과 근거를 하나씩 설명해요." },
  { id: "LIFESTYLE", name: "생활 속 장면으로", description: "제공한 실제 사용 사진으로 제품을 소개해요." },
  { id: "COMPARISON", name: "같은 기준으로 비교", description: "여러 제품의 근거 있는 특징을 같은 기준으로 비교해요." },
  { id: "REVIEW", name: "실제 후기 중심으로", description: "광고 사용을 확인한 원문과 출처를 함께 소개해요." },
  { id: "OFFER", name: "가격과 혜택을 분명하게", description: "정상가·혜택가·기간·조건을 빠짐없이 안내해요." },
] as const;
export const CREATIVE_PREFERENCES = [
  { id: "BIG_PHOTO", label: "큰 사진" }, { id: "SHORT_COPY", label: "짧은 글" },
  { id: "COLOR", label: "색감" }, { id: "FLOW", label: "내용 흐름" }, { id: "TONE", label: "말투" },
] as const;
export function chooseCreative(direction: CreativeDirection): CreativeChoice {
  return { version: "choice-v2", direction, preferences: [], layout: DIRECTION_RULES[direction].layout as CreativeLayout };
}
export function creativeError(choice: CreativeChoice | null, photoCount: number, sceneCount = 0, products: EvidenceProduct[] = [], mode = "PRODUCTS", today = koreanDate()): string | null {
  if (!choice) return null;
  if (!choice.preferences.length) return "예시에서 마음에 든 특징을 하나 이상 골라주세요";
  if (DIRECTION_RULES[choice.direction].sceneRequired && sceneCount === 0) return "실제로 쓰는 모습(생활 장면) 사진을 올려주세요. AI가 사용 장면으로 분류한 사진이 있어야 해요";
  const extra = evidenceError(choice, products, mode, today);
  if (extra) return extra;
  return photoCount === 0 ? "고른 예시를 만들려면 제품 또는 사용 장면 사진을 올려주세요" : null;
}

function koreanDate(): string {
  return new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Seoul", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
}
function validDate(s: string): boolean {
  return /^\d{4}-\d{2}-\d{2}$/.test(s) && !Number.isNaN(Date.parse(s)) && new Date(s).toISOString().slice(0, 10) === s;
}
function link(s: string): boolean {
  try { const u = new URL(s); return s.length <= 500 && ["http:", "https:"].includes(u.protocol) && !!u.hostname && !u.username && !u.password; } catch { return false; }
}
function filled(s: string, max: number): boolean { return !!s.trim() && s.length <= max; }
export function evidenceError(choice: CreativeChoice, products: EvidenceProduct[], mode: string, today: string): string | null {
  const { direction, evidence: e } = choice;
  const rule = DIRECTION_RULES[direction];
  if (!rule.evidence) return e ? "고른 방향에 맞는 자료만 남겨주세요" : null;
  if (!rule.allowsTopic && mode !== "PRODUCTS") return "비교·후기·혜택형은 제품 소개에서 골라주세요";
  if (rule.evidence === "comparison") {
    const c = e?.comparison;
    if (c && (c.criterion.trim().length > COMPARISON_CRITERION_MAX || c.unit.trim().length > COMPARISON_UNIT_MAX))
      return `카드에 싣는 비교 기준은 ${COMPARISON_CRITERION_MAX}자, 단위는 ${COMPARISON_UNIT_MAX}자까지예요`;
    if (!c || e?.review || e?.offer || products.length < 2 || products.length > 8 || !filled(c.criterion, 80) || !filled(c.unit, 40) || !validDate(c.checkedOn) || c.checkedOn > today || !c.confirmed)
      return "두 제품 이상을 고르고 비교 기준·단위·기준일과 비교 가능 여부를 확인해주세요";
    if (c.items.length !== products.length || new Set(c.items.map(i => i.productId)).size !== products.length || products.some((p, n) => !c.items.some(i => i.productId === p.id && p.facts.some(f => i.factId === `p${n + 1}_${f.code}` && f.evidence?.trim()))))
      return "비교할 특징을 제품마다 하나씩 골라주세요. 제품 순서를 바꿨다면 다시 확인해주세요";
    return null;
  }
  if (products.length !== 1) return "후기·혜택형은 해당 제품 하나를 골라주세요";
  if (rule.evidence === "review") {
    const v = e?.review;
    if (v && v.quote.trim().length > REVIEW_QUOTE_MAX) return `카드에 그대로 싣는 후기는 ${REVIEW_QUOTE_MAX}자까지예요. 더 짧은 후기를 골라주세요`;
    return v && !e?.comparison && !e?.offer && v.productId === products[0].id && filled(v.quote, 300) && link(v.sourceUrl) && v.approved ? null : "실제 후기 원문·출처와 광고 사용 가능 여부를 확인해주세요";
  }
  const o = e?.offer;
  if (!o || e?.review || e?.comparison || o.productId !== products[0].id || !Number.isSafeInteger(o.regularPrice) || !Number.isSafeInteger(o.salePrice) || o.salePrice! < 0 || o.regularPrice! <= o.salePrice! || o.regularPrice! > 1_000_000_000 || !o.confirmed)
    return "정상가와 더 낮은 혜택가(원)를 적고 실제 판매 조건을 확인해주세요";
  if (!validDate(o.startsOn) || !validDate(o.endsOn) || o.endsOn < o.startsOn || o.endsOn < today) return "혜택 기간을 확인해주세요. 이미 끝난 혜택은 만들 수 없어요";
  return filled(o.conditions, 300) && link(o.sourceUrl) && link(o.salesUrl) ? null : "혜택 조건·출처·구매 링크를 모두 적어주세요";
}
