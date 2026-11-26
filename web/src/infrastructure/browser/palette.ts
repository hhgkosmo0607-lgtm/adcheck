/** 사진에서 색 뽑기. 서버가 아니라 브라우저에서 한다 (사진 주소는 서버가 CORS를 열어 두었다). */

import { paletteFromPixels, autoColorFromPixels, averageColor } from "@/domain/shared/palette";

/** 같은 출처로 읽어야 픽셀을 읽을 수 있다 (crossOrigin) */
export function loadImage(url: string): Promise<HTMLImageElement> {
  return new Promise((resolve, reject) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => resolve(img);
    img.onerror = () => reject(new Error("사진을 읽지 못했어요"));
    img.src = url;
  });
}

function pixels(img: HTMLImageElement, max = 96): Uint8ClampedArray {
  const scale = Math.min(1, max / Math.max(img.naturalWidth, img.naturalHeight));
  const w = Math.max(1, Math.round(img.naturalWidth * scale));
  const h = Math.max(1, Math.round(img.naturalHeight * scale));
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d", { willReadFrequently: true })!;
  ctx.drawImage(img, 0, 0, w, h);
  return ctx.getImageData(0, 0, w, h).data;
}

/**
 * 사진들에서 어울리는 색 몇 개. 비슷한 색을 묶어 세고, 채도가 있는 색을 더 쳐주며,
 * 배경 흰색·검정·거의 회색은 뺀다. 서로 충분히 다른 색만 고른다.
 */
export async function extractPalette(urls: string[], count = 5): Promise<string[]> {
  const images: Uint8ClampedArray[] = [];
  for (const url of urls.slice(0, 3)) {
    try {
      images.push(pixels(await loadImage(url)));
    } catch {
      continue;
    }
  }
  return paletteFromPixels(images, count);
}

/**
 * 색을 "자동"으로 두면 카드에 쓰일 색 (미리보기용). 서버(CardRenderer의 사진 색 뽑기)와 같은 규칙:
 * 흰 배경·검정을 빼고 채도가 높은 픽셀일수록 더 쳐서 평균 색을 내고, 그 색 계열의 어두운 톤(명도 22%, 채도 50% 이하)으로.
 * 색이 거의 없는 사진(흑백·회색)이면 null (서버는 기본 남색을 쓴다).
 */
export async function autoCardColor(url: string): Promise<string | null> {
  let data: Uint8ClampedArray;
  try {
    const img = await loadImage(url);
    const n = 40;
    const canvas = document.createElement("canvas");
    canvas.width = n;
    canvas.height = n;
    const ctx = canvas.getContext("2d", { willReadFrequently: true })!;
    ctx.drawImage(img, 0, 0, n, n);
    data = ctx.getImageData(0, 0, n, n).data;
  } catch {
    return null;
  }
  return autoColorFromPixels(data);
}

/** 그린 사진 위 (x, y) 한 점의 색. x, y는 0~1 비율 */
export function colorAt(canvas: HTMLCanvasElement, x: number, y: number): string {
  const ctx = canvas.getContext("2d", { willReadFrequently: true })!;
  const px = Math.min(canvas.width - 1, Math.max(0, Math.floor(x * canvas.width)));
  const py = Math.min(canvas.height - 1, Math.max(0, Math.floor(y * canvas.height)));
  const d = ctx.getImageData(Math.max(0, px - 1), Math.max(0, py - 1), 3, 3).data; // 3×3 평균 (한 픽셀 잡음 줄이기)
  return averageColor(d);
}
