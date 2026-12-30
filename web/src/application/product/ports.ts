import type { components } from "@/api/schema";
import type { TextReview, TextReviewInput } from "@/domain/check/types";
import type { Adopted, Clash, DocumentId, StoreDocument, StoreFact } from "@/domain/product/store-types";

/** 화면이 쓰는 제품·장점·사진 동작. 서버 연결 방법은 구현에서 정한다. */
export interface ProductRepository {
  uploadPhoto(productId: string, file: File): Promise<components["schemas"]["PhotoView"]>;
  get(params: { id: string; }): Promise<components["schemas"]["ProductDetail"]>;
  /** 판매 페이지 글에 그대로 있는 후기 후보. 빈 칸이 있는 후보는 뺀다 */
  suggestReviews(params: { id: string; }): Promise<{ quote: string; sourceUrl: string }[]>;
  suggestSpecs(params: { id: string; }): Promise<components["schemas"]["SpecSuggestions"]>;
  suggestFacts(params: { id: string; }): Promise<components["schemas"]["Found"]>;
  addFact(params: { id: string; }, body: components["schemas"]["FactInput"]): Promise<components["schemas"]["BrandFact"]>;
  list(params: { brandId: string; }): Promise<components["schemas"]["ProductSummary"][]>;
  updateFact(params: { id: string; factId: string; }, body: components["schemas"]["FactInput"]): Promise<void>;
  removeFact(params: { id: string; factId: string; }): Promise<void>;
  findPhotos(params: { id: string; }, body: components["schemas"]["CandidateInput"]): Promise<components["schemas"]["Candidates"]>;
  importPhotos(params: { id: string; }, body: components["schemas"]["ImportInput"]): Promise<components["schemas"]["Imported"]>;
  /** 그 제품의 사진 전부를 원하는 순서로 저장한다. 맨 앞 사진이 대표(표지) */
  reorderPhotos(params: { id: string; }, body: components["schemas"]["PhotoOrderInput"]): Promise<components["schemas"]["ProductDetail"]>;
  removePhoto(params: { id: string; photoId: string; }): Promise<void>;
  create(params: { brandId: string; }, body: components["schemas"]["ProductInput"]): Promise<components["schemas"]["ProductDetail"]>;
  remove(params: { id: string; }): Promise<void>;
  update(params: { id: string; }, body: components["schemas"]["ProductInput"]): Promise<components["schemas"]["ProductDetail"]>;
  /** 상세 정보 줄 목록을 통째로 바꾼다 (빈 목록이면 지운다) */
  setSpecs(params: { id: string; }, body: components["schemas"]["SpecsInput"]): Promise<components["schemas"]["ProductDetail"]>;

  // ── 내 저장소 (docs/store-flow.md 6장. 아직 생성 규격에 없어 손으로 적은 타입을 쓴다) ──
  /** 값이 다르면 409와 clashes. 서로 다른 대상이라고 선택했을 때만 keepBoth를 보낸다. */
  confirmFact(params: { factId: string; keepBoth?: boolean }): Promise<StoreFact>;
  /** 확정 대기 사실 중 지금 값과 다른 것의 짝 목록 */
  factClashes(params: { id: string }): Promise<Clash[]>;
  /** 새 값으로 바꾸기: 새 사실은 확정, 옛 사실(replaces)은 이전 값이 된다 */
  adoptFact(params: { factId: string }, body: { replaces: string }): Promise<Adopted>;
  /** 이전 값 → 다시 확정 */
  restoreFact(params: { factId: string }): Promise<StoreFact>;
  /** 문서 올리기 (PDF·DOCX·PPTX·XLSX·TXT·MD). 읽기는 서버 대기열에서 한다 */
  uploadDocument(productId: string, file: File): Promise<DocumentId>;
  documents(params: { id: string }): Promise<StoreDocument[]>;
  /** 자료 한꺼번에 넣기: 제품을 정하지 않고 브랜드에 올린다. 서버가 읽으며 사실을 제품별로 나누고 없는 제품은 만든다 */
  uploadBrandDocument(brandId: string, file: File): Promise<DocumentId>;
  brandDocuments(params: { brandId: string }): Promise<StoreDocument[]>;
  /** 문서를 지우면 그 문서에서 온 사실도 지워진다 */
  removeDocument(params: { id: string }): Promise<void>;
  /** 받은 글 검수. 저장하지 않는다 */
  reviewText(params: { id: string }, body: TextReviewInput): Promise<TextReview>;
}
