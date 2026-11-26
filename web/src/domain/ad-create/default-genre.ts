import type { Genre } from "./types";

/** 같은 브랜드의 수정일 내림차순 목록. 직접 고른 값 → 제품 장르 → 최근 제품 장르. */
export function defaultGenre(chosen: Genre | null, productGenre: string | null | undefined, products: { genre?: string | null }[]): Genre | null {
  return chosen ?? ((productGenre || products.find(p => p.genre)?.genre || null) as Genre | null);
}
