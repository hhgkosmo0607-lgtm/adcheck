import type { PageBlock, PageFact, PageSection, PageView, StockPhoto } from "./types";

// ── 구역·블록 ──────────────────────────────────────────────

/** 구역 종류의 화면 이름. 서버가 구역마다 보내는 label을 쓰고, 없으면(예전 응답) 종류 이름 그대로 */
export function sectionLabel(section: Pick<PageSection, "kind" | "label">): string {
  return section.label?.trim() || section.kind;
}

/** 상세페이지 구성 이름 ("의류 구성"). 이름은 서버가 보낸 categoryLabel, 없으면 종류 이름. 업종이 없으면(블로그) null */
export function categoryLabel(page: Pick<PageView, "category" | "categoryLabel">): string | null {
  if (!page.category) return null;
  return `${page.categoryLabel?.trim() || page.category} 구성`;
}

export type BlockLook = "text" | "bullet" | "spec" | "notice";
const LOOK: Record<string, BlockLook> = { TEXT: "text", BULLET: "bullet", SPEC_ROW: "spec", NOTICE: "notice" };
export function blockLook(type: string): BlockLook {
  return LOOK[type] ?? "text";
}

/** SPEC_ROW 글 "이름|값"을 나눈다. 값에 |가 더 있어도 첫 번째에서만 나눈다 */
export function specRow(text: string): { name: string; value: string } {
  const at = text.indexOf("|");
  if (at < 0) return { name: "", value: text.trim() };
  return { name: text.slice(0, at).trim(), value: text.slice(at + 1).trim() };
}

export function blockAt(page: Pick<PageView, "sections">, sectionIndex: number, blockIndex: number): PageBlock | null {
  return page.sections?.[sectionIndex]?.blocks?.[blockIndex] ?? null;
}

/** 본문에서 블록·구역을 찾아가는 이름표 (스크롤·강조에 같이 쓴다) */
export function blockKey(sectionIndex: number, blockIndex: number | null | undefined): string {
  return blockIndex == null ? `page-section-${sectionIndex}` : `page-block-${sectionIndex}-${blockIndex}`;
}

/**
 * 서버의 근거 번호("fact_01")를 화면에 보일 이름("근거 1")으로. 표시만 바꾸고 서버로 보내는 값은 그대로 둔다.
 * 번호에 숫자가 없으면 목록에서의 순서를 쓰고, 그것도 없으면 "근거"만 보인다.
 */
export function evidenceLabel(code: string, facts?: readonly PageFact[] | null): string {
  const digits = /(\d+)\D*$/.exec(code)?.[1];
  if (digits) return `근거 ${Number(digits)}`;
  const at = facts?.findIndex(f => f.code === code) ?? -1;
  return at >= 0 ? `근거 ${at + 1}` : "근거";
}

/** 근거 번호 → 사실. 목록에 없는 번호는 null */
export function factOf(facts: readonly PageFact[] | null | undefined, code: string): PageFact | null {
  return facts?.find(f => f.code === code) ?? null;
}

// ── 구역 편집 (순서·지우기·사진) ──────────────────────────────

/**
 * 구역 하나를 한 칸 옮긴 새 순서 (서버에 보낼 값: i번째 값은 새 i번째 자리에 놓을 지금 구역 순번).
 * 맨 위를 더 위로, 맨 아래를 더 아래로 옮기면 null
 */
export function movedOrder(count: number, index: number, step: -1 | 1): number[] | null {
  const to = index + step;
  if (index < 0 || index >= count || to < 0 || to >= count) return null;
  const order = Array.from({ length: count }, (_, i) => i);
  [order[index], order[to]] = [order[to], order[index]];
  return order;
}

/** 필수 고지가 든 구역 (지울 수 없다. 서버도 막는다) */
export function hasNotice(section: Pick<PageSection, "blocks">): boolean {
  return (section.blocks ?? []).some(block => blockLook(block.type) === "notice");
}

/** 구역을 지울 수 있는지: 필수 고지가 없고 구역이 둘 이상 */
export function canRemoveSection(page: Pick<PageView, "sections">, index: number): boolean {
  const sections = page.sections ?? [];
  const section = sections[index];
  return !!section && sections.length > 1 && !hasNotice(section);
}

/** 구역 사진을 바꿀 수 있는지: 블로그·상세페이지 모두 제품 사진이 있다 */
export function canChangePhotos(page: Pick<PageView, "kind" | "photos">): boolean {
  return (page.photos ?? []).length > 0;
}

/** 참고 이미지는 제품 사진이 아니다. 이미 쓸 수 있는 사진이 있으면 구역에서 바로 고른다. */
export function needsPhotoUpload(page: Pick<PageView, "kind" | "sections" | "photos">): boolean {
  return page.kind === "BLOG" && !canChangePhotos(page) && !page.sections?.some(section => section.photoId || section.photoUrl);
}

/** 제품 사진을 우선한다. 첫 구역·도입·상세 구역에는 참고 이미지를 표시하지 않는다. */
export function stockFor(section: PageSection, index: number): StockPhoto | null {
  if (index <= 0 || section.photoId || section.photoUrl || !section.stockPhoto?.stock) return null;
  return section.kind === "BODY" || section.kind === "CLOSING" ? section.stockPhoto : null;
}

/** 구역 순서를 바꾸는 중일 때의 이름표 (편집 중 표시) */
export const ORDER_KEY = "page-sections-order";

