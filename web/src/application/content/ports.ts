import type { components } from "@/api/schema";

/** 화면이 쓰는 결과물·문장·공유·게시 동작. 서버 연결 방법은 구현에서 정한다. */
export interface ContentRepository {
  download(contentId: string, filename: string): Promise<void>;
  shareImages(urls: string[]): Promise<File[]>;
  edit(params: { id: string; }, body: components["schemas"]["Edit"]): Promise<components["schemas"]["Saved"]>;
  rewrite(params: { id: string; }, body: components["schemas"]["RewriteRequest"]): Promise<components["schemas"]["Saved"]>;
  photoChoices(params: { id: string; }): Promise<components["schemas"]["PhotoChoiceView"][]>;
  changePhoto(params: { id: string; }, body: components["schemas"]["PhotoChange"]): Promise<components["schemas"]["Saved"]>;
  restore(params: { id: string; }): Promise<components["schemas"]["Saved"]>;
  confirmKnowledge(params: { id: string; }): Promise<void>;
  posts(params: { contentId: string; }): Promise<components["schemas"]["PostView"][]>;
  publish(params: { contentId: string; }, body: components["schemas"]["PublishInput"]): Promise<components["schemas"]["PostView"]>;
}
