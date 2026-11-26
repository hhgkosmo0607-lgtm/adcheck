/** 브라우저 사진의 색을 읽는 포트. 구현은 app/providers.tsx에서 연결한다. */
export interface PhotoColors {
  loadImage(url: string): Promise<HTMLImageElement>;
  extractPalette(urls: string[], count?: number): Promise<string[]>;
  autoCardColor(url: string): Promise<string | null>;
  colorAt(canvas: HTMLCanvasElement, x: number, y: number): string;
}
