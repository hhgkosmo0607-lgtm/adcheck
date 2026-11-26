import type { components } from "@/api/schema";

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
}
