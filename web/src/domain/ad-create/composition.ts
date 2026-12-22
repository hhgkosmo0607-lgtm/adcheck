import type { Genre, Template, AdMode } from "./types";

/** 새 광고는 룩북형으로 시작하고 앱은 서비스 소개형을 쓴다. 사용자가 고른 구성은 장르가 바뀌어도 유지한다. */
export const GENRE_TEMPLATE: Partial<Record<Genre, Template>> = {
  GOODS: "FASHION_LOOK", BEAUTY: "FASHION_LOOK", FOOD: "FASHION_LOOK", FASHION: "FASHION_LOOK", APP: "APP_SHOWCASE",
};

/** 화면의 소개형은 하나다. 서버에 보낼 소개 구성은 위에서 고른 장르를 따른다. */
export function resolveTemplate(template: Template, genre: Genre | null): Template {
  if (template === "PRODUCT_INTRO" || template === "APP_SHOWCASE") {
    return genre === "APP" ? "APP_SHOWCASE" : "PRODUCT_INTRO";
  }
  return template;
}

/** 제품 수와 구성에 따른 최소 장수. */
export function minimumCards(template: Template, mode: AdMode, productCount: number): number {
  if (isPhotoOnly(template)) return PHOTO_ONLY_MIN;
  return Math.max(template === "INFO" ? 4 : 3, productCount + (mode === "TOPIC" ? 3 : 2));
}

/** 사진만 구성: 표지(브랜드·제품명) + 글 없는 사진 카드. 장수는 사진 수(2~10장)로 서버가 정한다. */
export const PHOTO_ONLY_MIN = 2;
const MAX_CARDS = 10;

/** 사진만 구성인지. 화면은 이 함수만 보고 장수·배치·사진 옵션을 숨긴다. */
export function isPhotoOnly(template: Template): boolean {
  return template === "PHOTO_ONLY";
}

/** 서버 규칙과 같다: 제품 하나·직접 구성일 때만 사진만·혼합형 구성을 쓸 수 있다. */
export function photoOnlyAllowed(mode: AdMode, productCount: number, manual: boolean): boolean {
  return mode === "PRODUCTS" && productCount <= 1 && manual;
}

/** 고른 구성을 지금 조건에서 쓸 수 있는 값으로. 사진만·혼합형을 못 쓰게 되면 고르지 않은 것으로 돌아간다. */
export function usableTemplate(chosen: Template | null, mode: AdMode, productCount: number, manual: boolean): Template | null {
  return chosen && (isPhotoOnly(chosen) || isMixed(chosen)) && !photoOnlyAllowed(mode, productCount, manual) ? null : chosen;
}

/** 사진만 구성에서 만들어질 장수. 사진이 모자라면 null */
export function photoOnlyCards(photoCount: number): number | null {
  return photoCount < PHOTO_ONLY_MIN ? null : Math.min(MAX_CARDS, photoCount);
}

/** 만들기 버튼을 막을 이유. 없으면 null */
export function compositionProblem(template: Template, photoCount: number): string | null {
  return isPhotoOnly(template) && photoOnlyCards(photoCount) === null ? "사진만 구성은 사진이 2장 이상 필요해요" : null;
}

/** 혼합형의 종류 판단도 이곳에서 한다. */
export function isMixed(template: Template): boolean { return template === "MIXED"; }

/** 서버 규칙과 같다: 룩북형 사진 카드는 자동 배치일 때 색 띠·글 칸 없이 사진을 꽉 채우고 글을 바로 얹는다 (구매 안내는 그늘). */
export function captionsPhotos(template: Template): boolean { return template === "FASHION_LOOK"; }

/** 백엔드 CardCount.auto와 같은 추천 장수. */
export const DEFAULT_CARDS = 8;
export function recommendedCards(minimum: number, factCount: number): number {
  return Math.max(minimum, Math.min(DEFAULT_CARDS, factCount + 2));
}
