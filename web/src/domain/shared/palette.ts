export type Rgb = [number, number, number];

export const hex = (c: Rgb) => "#" + c.map((v) => Math.round(v).toString(16).padStart(2, "0")).join("").toUpperCase();
const parse = (h: string): Rgb => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16)) as Rgb;

function luminance(c: Rgb) {
  const [r, g, b] = c.map((v) => {
    const s = v / 255;
    return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

function contrastWithWhite(c: Rgb) {
  return 1.05 / (luminance(c) + 0.05);
}

/**
 * 카드에 실제로 쓰일 색. 서버(Colors.forBrand)와 같은 규칙: 흰 글자와 대비가 4.5:1이 될 때까지 어둡게.
 * 화면에 이 색을 보여줘야 "고른 색과 카드 색이 다르다"는 혼란이 없다.
 */
export function cardColor(color: string): { color: string; adjusted: boolean } {
  let c = parse(color);
  let adjusted = false;
  for (let i = 0; i < 40 && contrastWithWhite(c) < 4.5; i++) {
    c = c.map((v) => Math.floor(v * 0.92)) as Rgb;
    adjusted = true;
  }
  return { color: hex(c), adjusted };
}

/** 읽어 온 사진 픽셀에서 추천 색을 계산한다. */
export function paletteFromPixels(images: Uint8ClampedArray[], count = 5): string[] {
  const buckets = new Map<number, { n: number; r: number; g: number; b: number }>();
  for (const data of images) {
    for (let i = 0; i < data.length; i += 4) {
      if (data[i + 3] < 200) continue;
      const [r, g, b] = [data[i], data[i + 1], data[i + 2]];
      const max = Math.max(r, g, b);
      const min = Math.min(r, g, b);
      if (min > 232 || max < 28) continue; // 흰 배경·검정
      const key = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
      const e = buckets.get(key) ?? { n: 0, r: 0, g: 0, b: 0 };
      e.n++;
      e.r += r;
      e.g += g;
      e.b += b;
      buckets.set(key, e);
    }
  }
  const ranked = [...buckets.values()]
    .map((e) => {
      const c: Rgb = [e.r / e.n, e.g / e.n, e.b / e.n];
      const sat = (Math.max(...c) - Math.min(...c)) / 255;
      return { c, score: e.n * Math.pow(0.1 + sat, 2) }; // 회색보다 색이 또렷한 쪽을 앞에
    })
    .sort((a, b) => b.score - a.score);
  const picked: Rgb[] = [];
  for (const { c } of ranked) {
    if (picked.every((p) => Math.hypot(p[0] - c[0], p[1] - c[1], p[2] - c[2]) > 55)) picked.push(c);
    if (picked.length >= count) break;
  }
  return picked.map(hex);
}

/** 표지 픽셀에서 자동 카드 색을 계산한다. 색이 적으면 null. */
export function autoColorFromPixels(data: Uint8ClampedArray): string | null {
  let r = 0, g = 0, b = 0, w = 0;
  for (let i = 0; i < data.length; i += 4) {
    const [R, G, B] = [data[i], data[i + 1], data[i + 2]];
    const mx = Math.max(R, G, B), mn = Math.min(R, G, B);
    const l = (mx + mn) / 510;
    if (l > 0.9 || l < 0.05) continue;
    const s = mx === mn ? 0 : (mx - mn) / (255 - Math.abs(mx + mn - 255));
    const wt = s * s + 0.01;
    r += R * wt;
    g += G * wt;
    b += B * wt;
    w += wt;
  }
  if (w < 0.5) return null;
  const [R, G, B] = [r / w / 255, g / w / 255, b / w / 255];
  const mx = Math.max(R, G, B), mn = Math.min(R, G, B);
  let h = 0, s = 0;
  if (mx !== mn) {
    const d = mx - mn;
    s = d / (1 - Math.abs(mx + mn - 1));
    h = mx === R ? ((G - B) / d) % 6 : mx === G ? (B - R) / d + 2 : (R - G) / d + 4;
    h *= 60;
    if (h < 0) h += 360;
  }
  s = Math.min(s, 0.5);
  if (s < 0.08) return null;
  const L = 0.22, C = (1 - Math.abs(2 * L - 1)) * s, X = C * (1 - Math.abs(((h / 60) % 2) - 1)), m = L - C / 2;
  const [r1, g1, b1] = h < 60 ? [C, X, 0] : h < 120 ? [X, C, 0] : h < 180 ? [0, C, X] : h < 240 ? [0, X, C] : h < 300 ? [X, 0, C] : [C, 0, X];
  return cardColor(hex([(r1 + m) * 255, (g1 + m) * 255, (b1 + m) * 255])).color;
}

/** 스포이트로 읽은 픽셀의 평균 색. */
export function averageColor(d: Uint8ClampedArray): string {
  let r = 0, g = 0, b = 0;
  for (let i = 0; i < d.length; i += 4) {
    r += d[i];
    g += d[i + 1];
    b += d[i + 2];
  }
  const n = d.length / 4;
  return hex([r / n, g / n, b / n]);
}
