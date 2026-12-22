import type { BlockPatch, CreatePage, ExportFormat, PageCategoryOption, PageExport, PageId, PageSummary, PageView } from "@/domain/page/types";

/** 화면이 쓰는 블로그 글·상세페이지 동작. 서버 연결 방법은 구현에서 정한다. */
export interface PageRepository {
  create(params: { productId: string }, body: CreatePage): Promise<PageId>;
  list(params: { productId: string }): Promise<PageSummary[]>;
  get(params: { id: string }): Promise<PageView>;
  /** 블록 글 고치기·지우기. 검수를 다시 돌린 결과를 받는다 */
  patchBlock(params: { id: string }, body: BlockPatch): Promise<PageView>;
  /** 구역 순서 바꾸기. order[i]는 새 i번째 자리에 놓을 지금 구역 순번 */
  reorderSections(params: { id: string }, order: number[]): Promise<PageView>;
  /** 구역 지우기. 필수 고지가 든 구역·하나뿐인 구역은 400 */
  removeSection(params: { id: string; index: number }): Promise<PageView>;
  /** 구역 사진 바꾸기. photoId가 null이면 사진을 뺀다 */
  changeSectionPhoto(params: { id: string; index: number }, photoId: string | null): Promise<PageView>;
  anotherStockPhoto(params: { id: string; index: number }): Promise<PageView>;
  /** 글은 그대로 두고 지금 사실로 규칙 검수를 다시 한다 (원본을 바로잡은 뒤). 다 만들어지지 않은 글은 409 */
  recheck(params: { id: string }): Promise<PageView>;
  retry(params: { id: string }): Promise<PageId>;
  /** 검수를 통과하지 못했으면 409 ApiError */
  export(params: { id: string; format: ExportFormat }): Promise<PageExport>;
  remove(params: { id: string }): Promise<void>;
  /** 상세페이지의 업종별 구성 선택지 (이름·설명은 서버가 정한다) */
  categories(): Promise<PageCategoryOption[]>;
}
