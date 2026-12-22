import type { PageCategory } from "../shared/page-category";

// 손으로 적은 page API 타입. 백엔드 규격이 나오면 생성 타입(api/schema.d.ts)으로 바꾼다.
// 근거: docs/page-module.md 5장 (경로·JSON 칸 이름 그대로).

export type PageKind = "BLOG" | "DETAIL";
export type PageStatus = "QUEUED" | "RUNNING" | "DONE" | "FAILED";
export type SectionKind = "INTRO" | "BODY" | "CLOSING" | "HERO" | "FEATURE" | "SPECS" | "HOWTO" | "PURCHASE"
  | "FIT" | "SIZE" | "CARE" | "INGREDIENTS" | "INGREDIENT_LIST" | "RAW_MATERIALS" | "NUTRITION";
export type { PageCategory };
export type BlockType = "TEXT" | "BULLET" | "SPEC_ROW" | "NOTICE";
export type Severity = "FAIL" | "CHECK";
export type ExportFormat = "md" | "html";

/** POST /api/products/{productId}/pages 요청 */
export interface CreatePage {
  kind: PageKind;
  includePrice: boolean;
  mustInclude?: string;
  tone?: string;
  /** 고른 사실 번호. 없거나 비면 확정 사실 전부 (docs/store-flow.md 6장) */
  factCodes?: string[];
  /** 글 끝에 붙일 필수 고지 */
  notices?: string[];
  /** 상세페이지의 업종별 구성. 비우면 서버가 제품 장르로 정한다. 블로그는 무시한다 */
  category?: PageCategory;
}

/** 만들기·다시 만들기 응답 (202) */
export interface PageId {
  id: string;
}

/** GET /api/products/{productId}/pages 의 한 줄 */
export interface PageSummary {
  id: string;
  kind: PageKind;
  status: PageStatus;
  title?: string | null;
  passed?: boolean | null;
  createdAt?: string | null;
}

export interface PageBlock {
  type: BlockType;
  text: string;
  factIds?: string[] | null;
}

export interface StockPhoto {
  provider: string;
  providerPhotoId: string;
  photographer: string;
  photographerUrl: string;
  photoPageUrl: string;
  imageUrl: string;
  stock: boolean;
}

export interface PageSection {
  kind: SectionKind;
  /** 구역 종류의 화면 이름 ("첫 화면"). 서버가 정한다 */
  label?: string | null;
  heading?: string | null;
  photoUrl?: string | null;
  /** 붙인 제품 사진 번호 (사진 바꾸기에서 지금 사진을 표시한다) */
  photoId?: string | null;
  stockPhoto?: StockPhoto | null;
  blocks?: PageBlock[] | null;
}

/** 구역에 붙일 수 있는 제품 사진 */
export interface PagePhoto {
  id: string;
  url: string;
}

export interface PageFinding {
  rule: string;
  severity: Severity;
  sectionIndex?: number | null;
  blockIndex?: number | null;
  found?: string | null;
  suggest?: string | null;
  message?: string | null;
}

export interface PageReport {
  passed: boolean;
  findings?: PageFinding[] | null;
}

export interface PageDropped {
  text: string;
  reason: string;
}

export interface PageFact {
  code: string;
  content: string;
  evidence?: string | null;
}

/** GET /api/pages/{id}, PATCH /api/pages/{id}/blocks 응답 */
export interface PageView {
  id: string;
  productId: string;
  kind: PageKind;
  locale?: string | null;
  status: PageStatus;
  stage?: string | null;
  title?: string | null;
  sections?: PageSection[] | null;
  report?: PageReport | null;
  dropped?: PageDropped[] | null;
  facts?: PageFact[] | null;
  images?: string[] | null;
  error?: string | null;
  /** 구역에 붙일 수 있는 제품 사진 (제품 사진 순서) */
  photos?: PagePhoto[] | null;
  /** 상세페이지의 업종별 구성. 블로그는 없다 */
  category?: PageCategory | null;
  /** 업종별 구성의 화면 이름 ("의류"). 서버가 정한다. 블로그는 없다 */
  categoryLabel?: string | null;
}

/** GET /api/pages/categories 의 한 줄: 만들기 화면의 상세페이지 구성 선택지. 이름·설명은 서버가 정한다 */
export interface PageCategoryOption {
  kind: PageCategory;
  label: string;
  hint?: string | null;
}

/** PATCH /api/pages/{id}/blocks 요청: 글 고치기 또는 지우기 */
export type BlockPatch =
  | { sectionIndex: number; blockIndex: number; text: string }
  | { sectionIndex: number; blockIndex: number; remove: true };

/** GET /api/pages/{id}/export?format=md|html 응답 */
export interface PageExport {
  format: ExportFormat;
  content: string;
}
