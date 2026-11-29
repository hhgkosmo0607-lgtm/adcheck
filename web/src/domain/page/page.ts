import type { BlockPatch, ExportFormat, PageBlock, PageFact, PageFinding, PageKind, PageSection, PageStatus, PageSummary, PageView } from "./types";

// 종류(BLOG·DETAIL)·상태·규칙에 따른 판단과 라벨은 이 파일 한 곳에서 고른다.

export const PAGE_KINDS: PageKind[] = ["BLOG", "DETAIL"];

const KIND: Record<PageKind, { label: string; create: string; making: string; hint: string }> = {
  BLOG: { label: "블로그 글", create: "블로그 글 만들기", making: "블로그 글을 쓰고 있어요", hint: "네이버 블로그 등에 붙여 넣는 소개 글" },
  DETAIL: { label: "상세페이지", create: "상세페이지 만들기", making: "상세페이지를 만들고 있어요", hint: "쇼핑몰 상세 설명에 넣는 긴 이미지와 글" },
};
export function kindLabel(kind: string): string {
  return KIND[kind as PageKind]?.label ?? kind;
}
export function createLabel(kind: PageKind): string {
  return KIND[kind].create;
}
/** 만들기 선택지 아래 한 줄 설명: 어디에 쓰는 결과물인지 */
export function kindHint(kind: PageKind): string {
  return KIND[kind].hint;
}

/** 장점(사실)이 하나도 없으면 서버가 400을 준다. 누르기 전에 알려 준다 */
export const NEEDS_FACTS = "확정된 사실이 하나 이상 있어야 블로그 글·상세페이지를 만들 수 있어요";
export function canCreatePage(factCount: number | null | undefined): boolean {
  return (factCount ?? 0) > 0;
}

/** 블로그는 글처럼 한 줄로 읽고, 상세페이지는 위에 이미지 미리보기를 둔다 */
export function showsImages(kind: string): boolean {
  return kind === "DETAIL";
}

const STATUS: Record<PageStatus, string> = { QUEUED: "제작 대기", RUNNING: "제작 중", DONE: "완료", FAILED: "실패" };
export function statusLabel(status: string): string {
  return STATUS[status as PageStatus] ?? status;
}
/** 진행 중이면 완료까지 주기적으로 다시 읽는다 */
export function isWorking(status: string | null | undefined): boolean {
  return status === "QUEUED" || status === "RUNNING";
}
export function isFailed(status: string | null | undefined): boolean {
  return status === "FAILED";
}
export function isDone(status: string | null | undefined): boolean {
  return status === "DONE";
}

export type Tone = "neutral" | "ok" | "warn" | "bad" | "accent";
export function statusTone(status: string): Tone {
  return isDone(status) ? "ok" : isFailed(status) ? "bad" : "accent";
}

// 서버 단계 이름(ad 모듈의 Stage)을 쉬운 말로. 모르는 값은 서버가 준 글을 그대로 쓴다.
const STAGE: Record<string, string> = {
  PLAN: "어떤 글을 쓸지 정하고 있어요",
  COPY: "글을 쓰고 있어요",
  REVIEW: "사실과 맞는지 검수하고 있어요",
  RENDER: "이미지를 그리고 있어요",
};
export function stageText(page: Pick<PageView, "status" | "stage" | "kind">): string {
  if (page.status === "QUEUED") return "곧 시작해요";
  const stage = page.stage?.trim();
  if (!stage) return KIND[page.kind]?.making ?? "만들고 있어요";
  return STAGE[stage] ?? stage;
}

/** 목록의 검수 칸: 완료된 것만 통과 여부를 보인다 */
export function summaryCheck(summary: Pick<PageSummary, "status" | "passed">): { label: string; tone: Tone } | null {
  if (!isDone(summary.status)) return null;
  return summary.passed ? { label: "검수 통과", tone: "ok" } : { label: "고칠 곳 있음", tone: "bad" };
}

/** 만들기 요청 본문: 빈 선택 칸은 보내지 않는다 */
export function createBody(kind: PageKind, options: { includePrice: boolean; mustInclude: string; tone: string }) {
  const mustInclude = options.mustInclude.trim();
  const tone = options.tone.trim();
  return { kind, includePrice: options.includePrice, ...(mustInclude && { mustInclude }), ...(tone && { tone }) };
}

// ── 구역·블록 ──────────────────────────────────────────────

const SECTION: Record<string, string> = {
  INTRO: "도입", BODY: "본문", CLOSING: "맺음",
  HERO: "첫 화면", FEATURE: "특징", SPECS: "상세 정보", HOWTO: "사용법", PURCHASE: "구매 안내",
  FIT: "핏·소재", SIZE: "사이즈", CARE: "세탁·관리", INGREDIENTS: "핵심 성분", INGREDIENT_LIST: "전성분",
};
export function sectionLabel(kind: string): string {
  return SECTION[kind] ?? kind;
}

const CATEGORY: Record<string, string> = { GENERAL: "일반", CLOTHING: "의류", COSMETICS: "화장품" };
/** 상세페이지 구성 이름 ("의류 구성"). 업종이 없으면(블로그) null */
export function categoryLabel(category: string | null | undefined): string | null {
  return category ? `${CATEGORY[category] ?? category} 구성` : null;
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

/** 구역 사진을 바꿀 수 있는지: 상세페이지이고 제품 사진이 있다 */
export function canChangePhotos(page: Pick<PageView, "kind" | "photos">): boolean {
  return showsImages(page.kind) && (page.photos ?? []).length > 0;
}

/** 구역 순서를 바꾸는 중일 때의 이름표 (편집 중 표시) */
export const ORDER_KEY = "page-sections-order";

// ── 검수 ──────────────────────────────────────────────────

// 규칙 이름은 받은 글 검수와 같이 쓰므로 shared에 둔다
export { ruleLabel } from "../shared/review-rules";

export function mustFix(finding: Pick<PageFinding, "severity">): boolean {
  return finding.severity === "FAIL";
}
export function severityLabel(finding: Pick<PageFinding, "severity">): { label: string; tone: Tone } {
  return mustFix(finding) ? { label: "고쳐야 함", tone: "bad" } : { label: "확인 권장", tone: "warn" };
}

export function findingsOf(page: Pick<PageView, "report">): PageFinding[] {
  return page.report?.findings ?? [];
}

/** 검수 상태 한눈에: 통과 여부, 고쳐야 할 곳·확인 권장 개수 */
export function reportCounts(page: Pick<PageView, "report">): { passed: boolean; fails: number; checks: number } {
  const findings = findingsOf(page);
  const fails = findings.filter(mustFix).length;
  return { passed: canExport(page), fails, checks: findings.length - fails };
}

/** 블록에 걸린 지적 (본문에서 그 문장 바로 아래에 보인다). 고쳐야 할 것이 앞 */
export function blockFindings(page: Pick<PageView, "report">, sectionIndex: number, blockIndex: number): PageFinding[] {
  const hits = findingsOf(page).filter(f => f.sectionIndex === sectionIndex && f.blockIndex === blockIndex);
  return [...hits.filter(mustFix), ...hits.filter(f => !mustFix(f))];
}

/** "고칠 곳 보기"가 데려갈 곳: 고쳐야 할 첫 지적의 본문 이름표. 본문에 없으면 null (검수표로 간다) */
export function firstFixTarget(page: Pick<PageView, "sections" | "report">): string | null {
  for (const finding of findingsOf(page)) {
    if (!mustFix(finding)) continue;
    const target = findingTarget(page, finding);
    if (target) return target;
  }
  return null;
}

/** 검수표 머리글: 통과/실패와 개수 */
export function reportSummary(page: Pick<PageView, "report">): { passed: boolean; title: string; detail: string } {
  const { passed, fails, checks } = reportCounts(page);
  const parts = [fails > 0 && `고쳐야 할 곳 ${fails}개`, checks > 0 && `확인하면 좋은 곳 ${checks}개`].filter(Boolean);
  return {
    passed,
    title: passed ? "검수를 통과했어요" : "검수에서 실패한 항목이 있어요",
    detail: parts.length ? parts.join(" · ") : "걸린 곳이 없어요",
  };
}

/** 블록에 걸린 지적 중 가장 무거운 것 (본문 표시용). 없으면 null */
export function blockSeverity(page: Pick<PageView, "report">, sectionIndex: number, blockIndex: number): Tone | null {
  const hits = findingsOf(page).filter(f => f.sectionIndex === sectionIndex && f.blockIndex === blockIndex);
  if (hits.length === 0) return null;
  return hits.some(mustFix) ? "bad" : "warn";
}

/** 지적이 가리키는 곳이 본문에 있으면 그 이름표, 없으면 null ("본문에서 보기"를 숨긴다) */
export function findingTarget(page: Pick<PageView, "sections">, finding: PageFinding): string | null {
  const { sectionIndex, blockIndex } = finding;
  // 서버는 제목 지적을 sectionIndex -1, 구역 전체 지적을 blockIndex -1로 보낸다
  if (sectionIndex == null || sectionIndex < 0 || !page.sections?.[sectionIndex]) return null;
  if (blockIndex == null || blockIndex < 0) return blockKey(sectionIndex, null);
  return blockAt(page, sectionIndex, blockIndex) ? blockKey(sectionIndex, blockIndex) : null;
}

/** 받침에 맞춰 "(으)로"를 고른다. 한글·숫자로 끝나지 않으면(%, ml 등) "(으)로" 그대로 */
export function roParticle(word: string): string {
  const last = word.trim().slice(-1);
  const code = last.charCodeAt(0);
  if (code >= 0xac00 && code <= 0xd7a3) {
    const jong = (code - 0xac00) % 28;
    return jong === 0 || jong === 8 ? "로" : "으로";
  }
  // 숫자는 읽는 소리의 받침을 따른다 (1·7·8은 ㄹ 받침, 2·4·5·9는 받침 없음)
  if (/[0-9]/.test(last)) return "24579178".includes(last) ? "로" : "으로";
  return "(으)로";
}
export function fixLabel(suggest: string): string {
  return `‘${suggest}’${roParticle(suggest)} 고치기`;
}

/** 글에서 틀린 낱말(found)을 바꿀 값(suggest)으로 바꾼다. 처음 나온 한 곳만. 없으면 null */
export function applySuggestion(text: string, found: string | null | undefined, suggest: string | null | undefined): string | null {
  if (!found || suggest == null || suggest === "") return null;
  const at = text.indexOf(found);
  if (at < 0) return null;
  return text.slice(0, at) + suggest + text.slice(at + found.length);
}

/** "…(으)로 고치기"로 보낼 PATCH 본문. 고칠 수 없으면 null (단추를 숨긴다) */
export function suggestionPatch(page: Pick<PageView, "sections">, finding: PageFinding): BlockPatch | null {
  const { sectionIndex, blockIndex } = finding;
  if (sectionIndex == null || blockIndex == null) return null;
  const block = blockAt(page, sectionIndex, blockIndex);
  if (!block) return null;
  const text = applySuggestion(block.text, finding.found, finding.suggest);
  return text == null || text === block.text ? null : { sectionIndex, blockIndex, text };
}

/** 고친 글 PATCH 본문. 바뀐 게 없거나 비었으면 null */
export function editPatch(page: Pick<PageView, "sections">, sectionIndex: number, blockIndex: number, draft: string): BlockPatch | null {
  const block = blockAt(page, sectionIndex, blockIndex);
  const text = draft.trim();
  if (!block || !text || text === block.text) return null;
  return { sectionIndex, blockIndex, text };
}

// ── 내보내기 ────────────────────────────────────────────────

export const EXPORT_BLOCKED = "검수에서 실패한 항목을 고치면 내보낼 수 있어요";

/** 검수를 통과해야 내보낼 수 있다 */
export function canExport(page: Pick<PageView, "report">): boolean {
  return page.report?.passed === true;
}

export type ExportAction = "COPY_TEXT" | "COPY_RICH" | "DOWNLOAD_MD" | "DOWNLOAD_IMAGES" | "COPY_HTML";
export interface ExportChoice {
  action: ExportAction;
  label: string;
  /** 끝난 뒤 보여 줄 말 */
  done: string;
  /** 서버에서 받아 올 형식. 없으면 화면에 있는 값으로 한다 */
  format?: ExportFormat;
}
const EXPORTS: Record<PageKind, ExportChoice[]> = {
  BLOG: [
    { action: "COPY_TEXT", label: "글 복사", done: "글을 복사했어요" },
    { action: "COPY_RICH", label: "서식 포함 복사", done: "서식과 함께 복사했어요. 블로그 글쓰기 화면에 붙여 넣으세요", format: "html" },
    { action: "DOWNLOAD_MD", label: ".md 내려받기", done: ".md 파일을 내려받았어요", format: "md" },
  ],
  DETAIL: [
    { action: "DOWNLOAD_IMAGES", label: "이미지 내려받기", done: "이미지를 내려받았어요" },
    { action: "COPY_HTML", label: "HTML 복사", done: "HTML을 복사했어요. 쇼핑몰 상세 설명에 붙여 넣으세요", format: "html" },
  ],
};
export function exportChoices(kind: string): ExportChoice[] {
  return EXPORTS[kind as PageKind] ?? [];
}

function blockLine(block: PageBlock): string {
  const look = blockLook(block.type);
  if (look === "bullet") return `- ${block.text}`;
  if (look === "spec") {
    const { name, value } = specRow(block.text);
    return name ? `${name}: ${value}` : value;
  }
  return block.text;
}
function sectionText(section: PageSection): string {
  const blocks = section.blocks ?? [];
  const lines: string[] = [];
  blocks.forEach((block, i) => {
    // 목록·표 줄은 붙여 쓰고, 문단 사이는 한 줄 띄운다
    const packed = i > 0 && blockLook(block.type) !== "text" && blockLook(blocks[i - 1].type) === blockLook(block.type);
    if (i > 0 && !packed) lines.push("");
    lines.push(blockLine(block));
  });
  return [section.heading?.trim(), lines.join("\n")].filter(Boolean).join("\n\n");
}
/** "글 복사"로 넣는 서식 없는 글: 제목, 구역 제목, 문단 */
export function plainText(page: Pick<PageView, "title" | "sections">): string {
  return [page.title?.trim(), ...(page.sections ?? []).map(sectionText)].filter(Boolean).join("\n\n");
}

/** 내려받는 파일 이름에 쓸 수 없는 글자를 뺀다 */
export function fileBase(page: Pick<PageView, "title" | "kind">): string {
  const clean = (page.title ?? "").replace(/[\\/:*?"<>|\u0000-\u001f]/g, " ").replace(/\s+/g, " ").trim().slice(0, 60);
  return clean || kindLabel(page.kind);
}
/** 이미지 파일 이름: 제목-01.png. 확장자는 주소에서 읽고 모르면 png */
export function imageFileName(page: Pick<PageView, "title" | "kind">, url: string, index: number): string {
  const ext = /\.(png|jpe?g|webp)(?:[?#]|$)/i.exec(url)?.[1].toLowerCase() ?? "png";
  return `${fileBase(page)}-${String(index + 1).padStart(2, "0")}.${ext}`;
}

/** 만든 때를 짧게 (한국 시간) */
export function formatWhen(iso: string | null | undefined): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("ko-KR", { timeZone: "Asia/Seoul", dateStyle: "short", timeStyle: "short" }).format(date);
}
