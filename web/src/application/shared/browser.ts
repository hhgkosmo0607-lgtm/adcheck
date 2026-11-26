/** 브라우저 저장·공유·이동·입력 기능의 계약. 구현은 조립 지점에서 넣는다. */
export interface BrowserFeatures {
  lastBrand(): string | null;
  rememberBrand(id: string): void;
  canShareFiles(): boolean;
  shareFiles(files: File[], caption: string): Promise<"copied" | "shared" | "cancelled">;
  navigate(url: string): void;
  confirm(message: string): boolean;
  onKeyDown(listener: (event: KeyboardEvent) => void): () => void;
  /** 글 복사. 서버에서 받아 올 글은 약속으로 넘겨 누른 순간에 복사를 시작한다 */
  copyText(text: string | Promise<string>): Promise<void>;
  /** 서식(html)과 서식 없는 글을 함께 복사 */
  copyRich(html: Promise<string>, plain: string): Promise<void>;
  /** 글을 파일로 내려받기 */
  saveText(filename: string, content: string, type: string): void;
  /** 주소의 파일(이미지)을 내려받기. 받아 올 수 없으면 새 창으로 연다 */
  saveUrl(url: string, filename: string): Promise<void>;
}
