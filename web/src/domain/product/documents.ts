import type { DocumentStatus, StoreDocument } from "./store-types";

// 자료(문서) 올리기: 받는 형식·한도·진행 상태 라벨. 근거: docs/store-flow.md 3장.

export const DOC_EXTENSIONS = ["pdf", "docx", "pptx", "xlsx", "txt", "md", "jpg", "jpeg", "png", "webp"];
export const DOC_ACCEPT = DOC_EXTENSIONS.map(e => `.${e}`).join(",");
export const DOC_MAX_BYTES = 30 * 1024 * 1024;
export const DOC_HINT = "PDF, DOCX, PPTX, XLSX, TXT, MD 파일과 라벨·포장 사진(JPG, PNG). 한 파일 30MB까지";

/** 올리기 전에 형식·크기를 본다. 올릴 수 있으면 null, 아니면 이유 */
export function documentProblem(name: string, size: number): string | null {
  const ext = /\.([^.]+)$/.exec(name)?.[1].toLowerCase() ?? "";
  if (!DOC_EXTENSIONS.includes(ext)) return `‘${name}’은(는) 올릴 수 없는 형식이에요. PDF, DOCX, PPTX, XLSX, TXT, MD 파일이나 사진(JPG, PNG, WEBP)을 골라 주세요`;
  if (size > DOC_MAX_BYTES) return `‘${name}’이(가) 30MB를 넘어요. 파일을 나눠 올려 주세요`;
  if (size === 0) return `‘${name}’은(는) 빈 파일이에요`;
  return null;
}

const STATUSES: DocumentStatus[] = ["QUEUED", "RUNNING", "DONE", "FAILED"];
type RawDocument = Partial<Record<keyof StoreDocument, unknown>>;

/** 서버 문서 목록 읽기. id 없는 줄은 빼고, 모르는 상태는 진행 중으로 본다 */
export function readDocuments(raw: unknown): StoreDocument[] {
  if (!Array.isArray(raw)) return [];
  return (raw as (RawDocument | null)[]).flatMap(d => {
    if (!d || typeof d.id !== "string") return [];
    const count = (v: unknown) => (typeof v === "number" && v >= 0 ? v : null);
    const str = (v: unknown) => (typeof v === "string" && v.trim() ? v : null);
    return [{
      id: d.id,
      name: str(d.name) ?? "이름 없는 문서",
      status: STATUSES.find(s => s === d.status) ?? "RUNNING",
      stage: str(d.stage), factCount: count(d.factCount), productCount: count(d.productCount), unreadPages: count(d.unreadPages), error: str(d.error), createdAt: str(d.createdAt),
    }];
  });
}

export function isDocWorking(doc: Pick<StoreDocument, "status">): boolean {
  return doc.status === "QUEUED" || doc.status === "RUNNING";
}
export function isDocFailed(doc: Pick<StoreDocument, "status">): boolean {
  return doc.status === "FAILED";
}
export function isDocDone(doc: Pick<StoreDocument, "status">): boolean {
  return doc.status === "DONE";
}
/** 하나라도 읽는 중이면 완료까지 주기적으로 다시 읽는다 */
export function anyDocWorking(docs: readonly Pick<StoreDocument, "status">[] | null | undefined): boolean {
  return (docs ?? []).some(isDocWorking);
}

/** 방금 읽기가 끝난 문서 (이전에는 진행 중이었거나 없던 것). 사실 목록을 다시 읽을 때를 알려 준다 */
export function newlyFinished(before: readonly StoreDocument[] | null | undefined, after: readonly StoreDocument[]): StoreDocument[] {
  if (!before) return [];
  const wasDone = new Set(before.filter(d => !isDocWorking(d)).map(d => d.id));
  return after.filter(d => !isDocWorking(d) && !wasDone.has(d.id));
}

export type DocTone = "ok" | "bad" | "accent";
export function docStatus(doc: Pick<StoreDocument, "status">): { label: string; tone: DocTone } {
  if (isDocDone(doc)) return { label: "읽기 완료", tone: "ok" };
  if (isDocFailed(doc)) return { label: "읽지 못함", tone: "bad" };
  return { label: doc.status === "QUEUED" ? "대기 중" : "읽는 중", tone: "accent" };
}

const STAGE: Record<string, string> = {
  EXTRACT: "문서의 글을 읽고 있어요",
  TEXT: "문서의 글을 읽고 있어요",
  FACTS: "사실을 뽑고 있어요",
  VERIFY: "원문과 맞는지 확인하고 있어요",
};
/** 문서 한 줄 아래의 설명: 진행 단계, 결과(뽑은 사실 수·못 읽은 쪽 수), 실패 이유 */
export function docDetail(doc: StoreDocument): string {
  if (isDocFailed(doc)) return doc.error || "문서를 읽지 못했어요. 지우고 다시 올려 주세요";
  if (isDocWorking(doc)) {
    if (doc.status === "QUEUED") return "곧 읽기 시작해요";
    const stage = doc.stage?.trim();
    return stage ? STAGE[stage] ?? stage : "문서를 읽고 있어요";
  }
  const facts = doc.factCount ?? 0;
  const unread = doc.unreadPages ?? 0;
  const found = facts > 0 ? `사실 ${facts}개를 뽑았어요` : "뽑은 사실이 없어요";
  return unread > 0 ? `${found} · 못 읽은 쪽 ${unread}쪽` : found;
}

/** 브랜드에 한꺼번에 올린 문서 한 줄 아래의 설명: 끝났으면 몇 개 제품에 사실 몇 개를 나눠 넣었는지 */
export function brandDocDetail(doc: StoreDocument): string {
  if (isDocFailed(doc) || isDocWorking(doc)) return docDetail(doc);
  const facts = doc.factCount ?? 0;
  const unread = doc.unreadPages ?? 0;
  const found = facts > 0 ? `제품 ${doc.productCount ?? 0}개에 사실 ${facts}개를 나눠 넣었어요 (확정 대기)` : "제품별로 나눌 사실을 찾지 못했어요";
  return unread > 0 ? `${found} · 못 읽은 쪽 ${unread}쪽` : found;
}

/** 브랜드 문서를 지울 때의 확인 글: 여러 제품에 들어간 사실이 함께 지워지고, 새로 만든 제품은 남는다 */
export function brandDocDeleteMessage(doc: Pick<StoreDocument, "name" | "factCount" | "productCount">): string {
  const facts = doc.factCount ?? 0;
  return facts > 0
    ? `‘${doc.name}’과 이 문서에서 제품 ${doc.productCount ?? 0}개에 넣은 사실 ${facts}개(확정한 것 포함)를 함께 지워요. 이 문서로 새로 생긴 제품은 남아요. 되돌릴 수 없어요.`
    : docDeleteMessage(doc);
}

/** 문서를 지울 때의 확인 글: 그 문서에서 온 사실도 지워진다 */
export function docDeleteMessage(doc: Pick<StoreDocument, "name" | "factCount">): string {
  const facts = doc.factCount ?? 0;
  return facts > 0
    ? `‘${doc.name}’과 이 문서에서 뽑은 사실 ${facts}개(확정한 것 포함)를 함께 지워요. 되돌릴 수 없어요.`
    : `‘${doc.name}’과 이 문서에서 뽑은 사실을 함께 지워요. 되돌릴 수 없어요.`;
}
