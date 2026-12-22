/** 상세페이지의 업종별 구성 */
export const PAGE_CATEGORIES = ["GENERAL", "CLOTHING", "COSMETICS", "FOOD"] as const;
export type PageCategory = typeof PAGE_CATEGORIES[number];
