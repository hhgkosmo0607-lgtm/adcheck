// 손으로 적은 내 저장소 API 타입 (사실의 새 칸·값이 다른 사실·문서).
// 백엔드 규격이 나오면 생성 타입(api/schema.d.ts)으로 바꾼다. 근거: docs/store-flow.md 2·3·6장 (경로·JSON 칸 이름 그대로).

export type FactStatus = "CONFIRMED" | "PENDING" | "RETIRED";
export type SourceKind = "MANUAL" | "PAGE" | "PHOTO" | "DOCUMENT";

export interface FactSource {
  kind: SourceKind;
  /** 문서 이름 또는 판매 페이지 주소 */
  name?: string | null;
  /** "3쪽", "슬라이드 2" 같은 위치 */
  locator?: string | null;
  /** 원문 인용 */
  quote?: string | null;
}

/** 화면이 쓰는 사실. 서버가 새 칸을 주지 않으면 확정·직접 입력으로 채운다 (facts.ts의 readFact) */
export interface StoreFact {
  id: string;
  code: string;
  content: string;
  evidence?: string | null;
  status: FactStatus;
  source: FactSource;
  /** 이 값을 대신한 새 사실의 id (이전 값일 때) */
  replacedBy?: string | null;
}

/** 서버가 준 그대로의 사실: 새 칸은 없을 수 있다 */
export interface RawFact {
  id?: string | null;
  code?: string | null;
  content?: string | null;
  evidence?: string | null;
  status?: string | null;
  source?: { kind?: string | null; name?: string | null; locator?: string | null; quote?: string | null } | null;
  replacedBy?: string | null;
}

/** GET /api/products/{id}/fact-clashes 의 한 짝, POST /api/facts/{id}/confirm 의 409 본문 { clashes } */
export interface Clash {
  pending: StoreFact;
  current: StoreFact;
  unit?: string | null;
  pendingValue?: string | null;
  currentValue?: string | null;
}

/** POST /api/facts/{factId}/adopt 응답 */
export interface Adopted {
  adopted: StoreFact;
  retired: StoreFact;
}

export type DocumentStatus = "QUEUED" | "RUNNING" | "DONE" | "FAILED";

/** GET /api/products/{id}/documents 의 한 줄 */
export interface StoreDocument {
  id: string;
  name: string;
  status: DocumentStatus;
  stage?: string | null;
  factCount?: number | null;
  /** 이 문서의 사실이 들어간 제품 수 (브랜드에 한꺼번에 올린 문서) */
  productCount?: number | null;
  unreadPages?: number | null;
  error?: string | null;
  createdAt?: string | null;
}

/** POST /api/products/{id}/documents 응답 (202) */
export interface DocumentId {
  id: string;
}
