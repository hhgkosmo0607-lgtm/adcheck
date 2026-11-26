import type { BlockPatch, CreatePage, ExportFormat, PageExport, PageId, PageSummary, PageView } from "@/domain/page/types";

/** 화면이 쓰는 블로그 글·상세페이지 동작. 서버 연결 방법은 구현에서 정한다. */
export interface PageRepository {
  create(params: { productId: string }, body: CreatePage): Promise<PageId>;
  list(params: { productId: string }): Promise<PageSummary[]>;
  get(params: { id: string }): Promise<PageView>;
  /** 블록 글 고치기·지우기. 검수를 다시 돌린 결과를 받는다 */
  patchBlock(params: { id: string }, body: BlockPatch): Promise<PageView>;
  retry(params: { id: string }): Promise<PageId>;
  /** 검수를 통과하지 못했으면 409 ApiError */
  export(params: { id: string; format: ExportFormat }): Promise<PageExport>;
  remove(params: { id: string }): Promise<void>;
}
