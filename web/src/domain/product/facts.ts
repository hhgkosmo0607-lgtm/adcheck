import type { Clash, FactSource, FactStatus, RawFact, SourceKind, StoreFact } from "./store-types";

// 사실의 상태(확정·확정 대기·이전 값)와 출처에 따른 판단·라벨은 이 파일 한 곳에서 고른다.

const STATUSES: FactStatus[] = ["CONFIRMED", "PENDING", "RETIRED"];
const KINDS: SourceKind[] = ["MANUAL", "PAGE", "PHOTO", "DOCUMENT"];

function text(value: unknown): string | null {
  return typeof value === "string" && value.trim() ? value.trim() : null;
}

/** 서버 사실 읽기. 새 칸이 없거나 모르는 값이면 확정·직접 입력으로 본다 (지금 서버에서도 화면이 깨지지 않게) */
export function readFact(raw: RawFact | null | undefined): StoreFact {
  const status = STATUSES.find(s => s === raw?.status) ?? "CONFIRMED";
  const kind = KINDS.find(k => k === raw?.source?.kind) ?? "MANUAL";
  return {
    id: raw?.id ?? "",
    code: raw?.code ?? "",
    content: raw?.content ?? "",
    evidence: text(raw?.evidence),
    status,
    source: { kind, name: text(raw?.source?.name), locator: text(raw?.source?.locator), quote: text(raw?.source?.quote) },
    replacedBy: text(raw?.replacedBy),
  };
}
export function readFacts(raw: readonly RawFact[] | null | undefined): StoreFact[] {
  return (raw ?? []).map(readFact);
}

export function isConfirmed(fact: Pick<StoreFact, "status">): boolean {
  return fact.status === "CONFIRMED";
}
export function isPending(fact: Pick<StoreFact, "status">): boolean {
  return fact.status === "PENDING";
}
export function isRetired(fact: Pick<StoreFact, "status">): boolean {
  return fact.status === "RETIRED";
}

export interface FactGroups {
  confirmed: StoreFact[];
  pending: StoreFact[];
  retired: StoreFact[];
}
/** 상태별 묶음. 묶음 안의 순서는 서버 순서 그대로 */
export function groupFacts(facts: readonly StoreFact[]): FactGroups {
  return { confirmed: facts.filter(isConfirmed), pending: facts.filter(isPending), retired: facts.filter(isRetired) };
}
/** 글에 들어갈 수 있는 사실: 확정된 것만 */
export function confirmedFacts(facts: readonly StoreFact[]): StoreFact[] {
  return facts.filter(isConfirmed);
}

/**
 * 제품 상세에서 확정된 사실만 남긴다. 인스타 광고처럼 확정 사실만 쓰는 화면이 확정 대기·이전 값을 고르게 두지 않는다.
 * 상태 칸이 없는 옛 응답은 확정으로 본다.
 */
export function withConfirmedFacts<T extends { facts?: RawFact[] | null }>(detail: T): T {
  return { ...detail, facts: (detail.facts ?? []).filter(f => isConfirmed(readFact(f))) };
}

/** 사실을 저장할 때 함께 보내는 출처 */
export interface FactSourceInput {
  kind: SourceKind;
  quote?: string;
}
/** 판매 페이지·사진에서 찾은 후보의 출처. 출처를 모르면 보내지 않는다 (서버가 직접 입력으로 저장) */
export function suggestionSource(suggestion: { source?: string | null; quote?: string | null }): FactSourceInput | undefined {
  const kind = suggestion.source === "PAGE" || suggestion.source === "PHOTO" ? suggestion.source : null;
  return kind ? { kind, quote: text(suggestion.quote) ?? undefined } : undefined;
}

export interface StoreCounts {
  confirmed: number;
  pending: number;
  photos: number;
}
/**
 * 저장소 카드의 숫자. 사실 목록을 읽었으면 상태별로 세고,
 * 못 읽었으면 목록 응답의 factCount를 확정 수로 본다 (확정 대기는 0).
 */
export function storeCounts(summary: { factCount?: number | null; photoCount?: number | null }, facts: readonly StoreFact[] | null | undefined): StoreCounts {
  const photos = summary.photoCount ?? 0;
  if (!facts) return { confirmed: summary.factCount ?? 0, pending: 0, photos };
  const groups = groupFacts(facts);
  return { confirmed: groups.confirmed.length, pending: groups.pending.length, photos };
}

/**
 * 이름이 같은 제품 (띄어쓰기·대소문자·기호 무시, 서버의 ProductNames와 같은 비교).
 * 자료를 한꺼번에 넣으면 그 이름의 사실은 목록 앞쪽(최근에 고친) 제품에만 들어가므로 화면에서 알린다.
 */
export function duplicateNames(names: readonly string[]): string[] {
  const key = (name: string) => name.replace(/[^\p{L}\p{N}]+/gu, "").toLowerCase();
  const seen = new Map<string, string>();
  const out = new Set<string>();
  for (const name of names) {
    const k = key(name);
    if (!k) continue;
    if (seen.has(k)) out.add(seen.get(k)!);
    else seen.set(k, name);
  }
  return [...out];
}

const KIND_LABEL: Record<SourceKind, string> = { MANUAL: "직접 입력", PAGE: "판매 페이지", PHOTO: "사진", DOCUMENT: "문서" };
export function sourceKindLabel(kind: SourceKind): string {
  return KIND_LABEL[kind];
}
/** 출처 한 줄: "직접 입력", "판매 페이지", "사진", "제안서.pdf · 3쪽" */
export function sourceLabel(source: FactSource): string {
  if (source.kind !== "DOCUMENT") return KIND_LABEL[source.kind];
  return [source.name || KIND_LABEL.DOCUMENT, source.locator].filter(Boolean).join(" · ");
}
/** 판매 페이지 출처의 주소. http(s) 주소일 때만 링크로 연다 */
export function sourceLink(source: FactSource): string | null {
  return source.kind === "PAGE" && source.name && /^https?:\/\//i.test(source.name) ? source.name : null;
}
/** 출처를 눌렀을 때 펼칠 것이 있는지: 원문 인용·근거·주소 */
export function hasSourceDetail(fact: Pick<StoreFact, "source" | "evidence">): boolean {
  return !!(fact.source.quote || fact.evidence || sourceLink(fact.source));
}

/** 이전 값을 대신한 지금 사실. 목록에 없으면 null */
export function replacementOf(fact: Pick<StoreFact, "replacedBy">, facts: readonly StoreFact[]): StoreFact | null {
  return fact.replacedBy ? facts.find(f => f.id === fact.replacedBy) ?? null : null;
}

// ── 값이 다른 사실 ──────────────────────────────────────────

type RawClash = { pending?: RawFact | null; current?: RawFact | null; unit?: string | null; pendingValue?: string | null; currentValue?: string | null };

/** 서버의 짝 목록 읽기. 두 사실이 다 있는 짝만 남긴다 */
export function readClashes(raw: unknown): Clash[] {
  if (!Array.isArray(raw)) return [];
  return (raw as RawClash[]).flatMap(c => {
    if (!c?.pending?.id || !c?.current?.id) return [];
    return [{ pending: readFact(c.pending), current: readFact(c.current), unit: text(c.unit), pendingValue: text(c.pendingValue), currentValue: text(c.currentValue) }];
  });
}
/** 확정이 409로 막혔을 때 오류 본문 { clashes: [...] }에서 짝을 꺼낸다 */
export function clashesFromError(body: unknown): Clash[] {
  return readClashes((body as { clashes?: unknown } | null | undefined)?.clashes);
}
/** 같은 짝(확정 대기 id + 지금 값 id)은 한 번만 */
export function mergeClashes(a: readonly Clash[], b: readonly Clash[]): Clash[] {
  const seen = new Set<string>();
  return [...a, ...b].filter(c => {
    const key = `${c.pending.id}:${c.current.id}`;
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}
/** 비교 중인 확정 대기 사실은 대기 목록에서 빼고 비교 칸에서만 보인다 */
export function pendingWithoutClash(pending: readonly StoreFact[], clashes: readonly Clash[]): StoreFact[] {
  const inClash = new Set(clashes.map(c => c.pending.id));
  return pending.filter(f => !inClash.has(f.id));
}
/** 둘 다 확정할 때 지금 값은 그대로 두고 대기 사실만 확정한다. */
export function keepBothRequest(clash: Clash) {
  return { factId: clash.pending.id, keepBoth: true };
}

/** 나란히 보여 줄 값: 단위가 값에 이미 붙어 있지 않으면 붙인다. 값이 없으면 null */
export function clashValue(value: string | null | undefined, unit: string | null | undefined): string | null {
  if (!value) return null;
  return unit && /^[\d,.\s]+$/.test(value) ? `${value}${unit}` : value;
}

/** 제품 상세의 비교 결과. 행의 내용과 상태는 같은 응답의 사실 목록에서 읽는다. */
export interface FactReview {
  conflicts?: { factId?: string; currentId?: string; value?: string; currentValue?: string; unit?: string }[];
  matchesConfirmed?: string[];
  matchesPending?: string[];
}

export function reviewFacts(facts: readonly StoreFact[], review?: FactReview, refused: readonly Clash[] = []) {
  const byId = new Map(facts.map(f => [f.id, f]));
  const duplicates = new Map<string, string>();
  for (const id of review?.matchesPending ?? []) duplicates.set(id, "같은 내용이 또 있어요");
  for (const id of review?.matchesConfirmed ?? []) duplicates.set(id, "이미 확정한 사실과 같아요");

  const listed: Clash[] = [];
  const warnings = new Map<string, string>();
  for (const pair of review?.conflicts ?? []) {
    const fact = pair.factId && byId.get(pair.factId);
    const current = pair.currentId && byId.get(pair.currentId);
    if (!fact || !current || fact === current || !isConfirmed(current)) continue;
    const { value, currentValue, unit } = pair;
    if (isPending(fact)) {
      listed.push({ pending: fact, current, pendingValue: value, currentValue, unit });
    } else if (isConfirmed(fact)) {
      const warning = difference("값이 다른 확정 사실이 있어요", value, currentValue, unit);
      warnings.set(fact.id, warning);
      warnings.set(current.id, warning);
    }
  }
  const clashes = mergeClashes(refused, listed);
  const seen = new Set<string>();
  const multiple = new Set<string>();
  for (const { pending } of clashes) {
    if (seen.has(pending.id)) multiple.add(pending.id);
    seen.add(pending.id);
  }
  return { clashes, duplicates, warnings, multiple };
}

function difference(label: string, first?: string | null, second?: string | null, unit?: string | null) {
  return first && second ? `${label}: ${clashValue(first, unit)} ↔ ${clashValue(second, unit)}` : label;
}

export function clashMessage(clash: Clash) {
  return difference("이미 확정한 사실과 값이 달라요", clash.currentValue, clash.pendingValue, clash.unit);
}
