// 만들기 3단계(① 제품 ② 내용 구성 ③ 결과물)의 선택·요청 조립·주소. 근거: docs/store-flow.md 1·4·6장.
// 결과물 종류에 따른 판단은 이 파일 한 곳에서 한다.

export type Output = "INSTAGRAM" | "BLOG" | "DETAIL";
/** 블로그·상세는 page API로 바로 만들고, 인스타 광고는 기존 광고 제작 흐름(/new)으로 넘긴다 */
export type PageOutput = Exclude<Output, "INSTAGRAM">;

export const OUTPUTS: { kind: Output; label: string; hint: string }[] = [
  { kind: "INSTAGRAM", label: "인스타 광고", hint: "여러 장을 넘겨 보는 카드 광고. 사진과 구성은 다음 화면에서 골라요. 아래에서 고른 사실만 써요" },
  { kind: "BLOG", label: "블로그 글", hint: "네이버 블로그 등에 붙여 넣는 소개 글" },
  { kind: "DETAIL", label: "상세페이지", hint: "쇼핑몰 상세 설명에 넣는 긴 이미지와 글" },
];
export function outputLabel(kind: string): string {
  return OUTPUTS.find(o => o.kind === kind)?.label ?? kind;
}

/** 상세페이지의 업종별 구성. 서버가 업종마다 구역과 순서를 정한다 (docs/page-module.md) */
export type Category = "GENERAL" | "CLOTHING" | "COSMETICS";
export const CATEGORIES: { kind: Category; label: string; hint: string }[] = [
  { kind: "GENERAL", label: "일반", hint: "특징 · 상세 정보 · 사용법" },
  { kind: "CLOTHING", label: "의류", hint: "특징 · 핏·소재 · 사이즈 표 · 세탁·관리" },
  { kind: "COSMETICS", label: "화장품", hint: "특징 · 핵심 성분 · 사용법 · 전성분 · 사용 시 주의사항(자동)" },
];
/** 제품의 마지막 광고 장르로 처음 고를 구성을 정한다 (서버와 같은 기준) */
export function categoryFromGenre(genre: string | null | undefined): Category {
  return genre === "FASHION" ? "CLOTHING" : genre === "BEAUTY" ? "COSMETICS" : "GENERAL";
}
/** 상세페이지를 골랐는지 (구성 고르기를 보인다) */
export function wantsDetail(outputs: readonly Output[]): boolean {
  return outputs.includes("DETAIL");
}

export interface Composition {
  outputs: Output[];
  /** 넣기로 체크한 사실 번호 */
  factCodes: string[];
  /** 넣기로 체크한 필수 고지 */
  notices: string[];
  mustInclude: string;
  includePrice: boolean;
  tone: string;
  /** 상세페이지의 업종별 구성 */
  category: Category;
}

/** 처음 상태: 사실·고지는 모두 체크, 결과물은 고르지 않음, 구성은 제품 장르로 */
export function startComposition(factCodes: readonly string[], notices: readonly string[], category: Category = "GENERAL"): Composition {
  return { outputs: [], factCodes: [...factCodes], notices: [...notices], mustInclude: "", includePrice: true, tone: "", category };
}

/** 적던 내용 구성을 글로 (탭에 기억해 둔다). 그때의 사실·고지 목록도 함께 적어, 그 뒤 새로 생긴 것을 가려낸다 */
export function keepComposition(c: Composition, factCodes: readonly string[], notices: readonly string[]): string {
  return JSON.stringify({ c, factCodes, notices });
}

/**
 * 기억해 둔 내용 구성을 되살린다. 지금 없는 사실·고지는 빼고, 그 뒤 새로 생긴 사실·고지는 처음처럼 체크한다.
 * 읽을 수 없으면 null (처음 상태로 시작).
 */
export function restoreComposition(raw: string | null, factCodes: readonly string[], notices: readonly string[], category: Category = "GENERAL"): Composition | null {
  if (!raw) return null;
  try {
    const saved = JSON.parse(raw) as { c?: Partial<Composition>; factCodes?: unknown; notices?: unknown };
    const c = saved.c;
    if (!c || typeof c !== "object") return null;
    const strings = (v: unknown): string[] => (Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : []);
    const pick = (all: readonly string[], picked: string[], known: string[]) => all.filter(v => picked.includes(v) || !known.includes(v));
    const kinds = OUTPUTS.map(o => o.kind);
    return {
      outputs: kinds.filter(k => strings(c.outputs).includes(k)),
      factCodes: pick(factCodes, strings(c.factCodes), strings(saved.factCodes)),
      notices: pick(notices, strings(c.notices), strings(saved.notices)),
      mustInclude: typeof c.mustInclude === "string" ? c.mustInclude : "",
      includePrice: c.includePrice !== false,
      tone: typeof c.tone === "string" ? c.tone : "",
      category: CATEGORIES.find(x => x.kind === c.category)?.kind ?? category,
    };
  } catch {
    return null;
  }
}

/** 체크 켜고 끄기. 순서는 기준 목록(all)을 따른다 */
export function toggle<T>(picked: readonly T[], value: T, all: readonly T[]): T[] {
  const next = picked.includes(value) ? picked.filter(v => v !== value) : [...picked, value];
  return all.filter(v => next.includes(v));
}

export function pageOutputs(outputs: readonly Output[]): PageOutput[] {
  return OUTPUTS.map(o => o.kind).filter((k): k is PageOutput => k !== "INSTAGRAM" && outputs.includes(k));
}
export function wantsAd(outputs: readonly Output[]): boolean {
  return outputs.includes("INSTAGRAM");
}

/** 만들기를 누를 수 없는 이유. 누를 수 있으면 null */
export function composeProblem(c: Pick<Composition, "outputs" | "factCodes">): string | null {
  if (c.outputs.length === 0) return "만들 결과물을 하나 이상 골라 주세요";
  if (c.factCodes.length === 0) return "넣을 사실을 하나 이상 골라 주세요";
  return null;
}

export interface PageRequest {
  kind: PageOutput;
  includePrice: boolean;
  mustInclude?: string;
  tone?: string;
  factCodes?: string[];
  notices?: string[];
  category?: Category;
}

/**
 * 블로그·상세 요청 본문 (고른 종류마다 하나). 빈 선택 칸은 보내지 않는다.
 * 사실을 모두 골랐으면 factCodes를 빼고(서버가 확정 전부를 쓴다), 일부만 골랐으면 그 번호만 보낸다.
 * 업종별 구성(category)은 상세페이지에만 보낸다.
 */
export function pageRequests(c: Composition, allFactCodes: readonly string[]): PageRequest[] {
  const mustInclude = c.mustInclude.trim();
  const tone = c.tone.trim();
  const picked = allFactCodes.filter(code => c.factCodes.includes(code));
  const subset = picked.length < allFactCodes.length;
  return pageOutputs(c.outputs).map(kind => ({
    kind,
    includePrice: c.includePrice,
    ...(mustInclude && { mustInclude }),
    ...(tone && { tone }),
    ...(subset && { factCodes: picked }),
    ...(c.notices.length > 0 && { notices: [...c.notices] }),
    ...(kind === "DETAIL" && { category: c.category }),
  }));
}

/** 오른쪽 요약: 고른 사실·결과물·고지 수 */
export function compositionSummary(c: Composition): { facts: number; outputs: number; notices: number; labels: string[] } {
  return { facts: c.factCodes.length, outputs: c.outputs.length, notices: c.notices.length, labels: OUTPUTS.filter(o => c.outputs.includes(o.kind)).map(o => o.label) };
}

// ── 단계와 주소 ─────────────────────────────────────────────

export type MakeStep = 1 | 2 | 3;
export const MAKE_STEPS: { step: MakeStep; label: string }[] = [
  { step: 1, label: "제품" },
  { step: 2, label: "내용 구성" },
  { step: 3, label: "결과물" },
];

export function makeHref(productId?: string | null): string {
  return productId ? `/make?product=${encodeURIComponent(productId)}` : "/make";
}
/** 인스타 광고: 제품이 선택된 채로 기존 광고 제작 흐름으로 */
/** 인스타 광고 만들기 주소. 고른 사실 번호를 함께 넘긴다 (비었으면 확정 사실을 모두 쓴다) */
export function adHref(productId: string, facts: readonly string[] = []): string {
  const chosen = facts.length > 0 ? `&facts=${facts.map(encodeURIComponent).join(",")}` : "";
  return `/new?product=${encodeURIComponent(productId)}${chosen}`;
}

/** 주소의 고른 사실 번호 (facts=fact_01,fact_02) */
export function readFactCodes(value: string | null): string[] {
  return (value ?? "").split(",").map(v => v.trim()).filter((v, i, all) => v && all.indexOf(v) === i);
}

/** 단계 표시: 지금 단계보다 앞 단계만 돌아갈 주소를 준다 */
export function stepLinks(current: MakeStep, productId?: string | null): { step: MakeStep; label: string; state: "done" | "now" | "later"; href: string | null }[] {
  return MAKE_STEPS.map(({ step, label }) => ({
    step, label,
    state: step < current ? "done" : step === current ? "now" : "later",
    href: step >= current ? null : step === 1 ? makeHref() : productId ? makeHref(productId) : null,
  }));
}

export interface MadeResult {
  productId: string | null;
  /** 만든 글의 id (탭 순서) */
  ids: string[];
  /** 인스타 광고도 골랐는지 */
  ad: boolean;
  /** 요청하지 못한 종류 */
  failed: PageOutput[];
  /** 고른 사실 번호 (인스타 광고 만들기로 넘긴다) */
  facts: string[];
}

/** 결과 화면 주소. 새로 고쳐도 같은 탭이 보이게 만든 글의 id를 주소에 담는다 */
export function resultHref(result: MadeResult): string {
  const parts = [
    result.productId && `product=${encodeURIComponent(result.productId)}`,
    result.ids.length > 0 && `ids=${result.ids.map(encodeURIComponent).join(",")}`,
    result.ad && "ad=1",
    result.ad && result.facts.length > 0 && `facts=${result.facts.map(encodeURIComponent).join(",")}`,
    result.failed.length > 0 && `failed=${result.failed.join(",")}`,
  ].filter(Boolean);
  return `/make/result${parts.length ? `?${parts.join("&")}` : ""}`;
}

/** 결과 화면 주소 읽기. get은 URLSearchParams.get과 같은 모양 */
export function readResult(get: (name: string) => string | null): MadeResult {
  const list = (name: string) => (get(name) ?? "").split(",").map(v => v.trim()).filter(Boolean);
  const ids = list("ids").filter((id, i, all) => all.indexOf(id) === i);
  const failed = list("failed").filter((k): k is PageOutput => k === "BLOG" || k === "DETAIL");
  return { productId: get("product") || null, ids, ad: get("ad") === "1", failed, facts: readFactCodes(get("facts")) };
}

/** 다시 만들기로 번호가 바뀌면 같은 자리의 id를 바꾼다 */
export function replaceId(result: MadeResult, from: string, to: string): MadeResult {
  return { ...result, ids: result.ids.map(id => (id === from ? to : id)) };
}
/** 지운 글은 탭에서 뺀다 */
export function removeId(result: MadeResult, id: string): MadeResult {
  return { ...result, ids: result.ids.filter(v => v !== id) };
}
