import type { components } from "@/api/schema";

/** 화면이 쓰는 브랜드·로고·인스타 연결 동작. 서버 연결 방법은 구현에서 정한다. */
/** 브랜드 저장 본문: 생성 규격에 아직 없는 필수 고지(requiredNotices)를 함께 보낸다 (docs/store-flow.md 6장) */
export type ShopInput = components["schemas"]["BrandInput"] & { requiredNotices?: string[] };

export interface BrandRepository {
  remove(params: { id: string }): Promise<void>;
  instagram(brandId: string): Promise<components["schemas"]["IgAccountView"] | null>;
  uploadLogo(brandId: string, file: File): Promise<void>;
  uploadTopicPhoto(brandId: string, file: File): Promise<components["schemas"]["PhotoView"]>;
  create(body: components["schemas"]["BrandInput"]): Promise<components["schemas"]["Brand"]>;
  connectInstagram(params: { brandId: string; }): Promise<components["schemas"]["ConnectUrl"]>;
  setInstagramNature(params: { brandId: string; }, body: components["schemas"]["NatureInput"]): Promise<void>;
  setAutoPublish(params: { brandId: string; }, body: components["schemas"]["AutoPublishInput"]): Promise<void>;
  disconnectInstagram(params: { brandId: string; }): Promise<void>;
  removeLogo(params: { id: string; }): Promise<void>;
  list(): Promise<components["schemas"]["BrandListItem"][]>;
  get(params: { id: string; }): Promise<components["schemas"]["BrandDetail"]>;
  update(params: { id: string; }, body: ShopInput): Promise<components["schemas"]["Brand"]>;
}
