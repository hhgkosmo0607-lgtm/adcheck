/** 브랜드 목록 왼쪽 표시: 로고가 있으면 로고, 없으면 대표 색 네모. */
export type BrandMark = { kind: "logo"; url: string } | { kind: "color"; color: string };

export const DEFAULT_BRAND_COLOR = "#1F2A44";

export function brandMark(brand: { logoUrl?: string | null; design?: { primaryColor?: string | null } | null }): BrandMark {
  if (brand.logoUrl) return { kind: "logo", url: brand.logoUrl };
  return { kind: "color", color: brand.design?.primaryColor || DEFAULT_BRAND_COLOR };
}
