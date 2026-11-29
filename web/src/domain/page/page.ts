import type { PageKind, PageStatus, PageSummary, PageView } from "./types";

// 글 종류(BLOG·DETAIL)·상태·진행 단계에 따른 판단과 라벨. 구역·블록은 sections.ts, 검수는 review.ts, 내보내기는 export.ts.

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

/** 만든 때를 짧게 (한국 시간) */
export function formatWhen(iso: string | null | undefined): string {
  if (!iso) return "";
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return "";
  return new Intl.DateTimeFormat("ko-KR", { timeZone: "Asia/Seoul", dateStyle: "short", timeStyle: "short" }).format(date);
}
