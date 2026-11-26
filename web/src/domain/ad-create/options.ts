import { isMixed } from "./composition";
import type { AdOptions, BrandDefaults, Genre, Template } from "./types";

/** 지난번 광고에서 고른 값(브랜드에 기억됨), 처음이면 지금 동작 그대로(자동·가격 넣기·누끼 안 함) */
export function defaultOptions(brand: BrandDefaults | undefined): AdOptions {
  const d = brand?.design;
  return {
    photoUse: d?.photoUse ?? "AUTO",
    textLayout: d?.textLayout ?? "AUTO",
    showPrice: d?.showPrice ?? true,
    cutout: false, // 보류 중
  };
}

/** 접힌 칸 제목 옆에 보이는 한 줄. 기본값과 다른 것만 */
export function optionsSummary(v: AdOptions): string {
  const parts = [];
  if (v.photoUse === "ALL") parts.push("사진 전부");
  if (v.textLayout === "OVERLAY") parts.push("사진 위에 글");
  if (v.textLayout === "SEPARATE") parts.push("사진·글 따로");
  if (!v.showPrice) parts.push("가격 빼기");
  return parts.length ? parts.join(" · ") : "기본";
}

/** 요청에 실어 보낼 값 (look 안에 함께 보낸다) */
export function optionsBody(v: AdOptions) {
  return { photoUse: v.photoUse, textLayout: v.textLayout, showPrice: v.showPrice, cutout: v.cutout };
}


/** 혼합형 보정을 먼저 적용한다. 저장한 사용자 선택은 바꾸지 않는다. */
export function effectiveOptions(options: AdOptions, template: Template, genre: Genre | null): AdOptions {
  if (isMixed(template)) return { ...options, photoUse: "AUTO", textLayout: "AUTO", showPrice: false };
  if (separateScreens(genre)) return { ...options, textLayout: "SEPARATE" };
  // 사진·글 배치에는 '자동'이 없다. 예전에 기억된 자동은 구성의 기본 배치로 바꿔 보낸다
  return options.textLayout === "AUTO" ? { ...options, textLayout: defaultLayout(template) } : options;
}

/** 사진·글 배치 기본값: 룩북형은 사진 위에 글, 나머지는 사진과 글 따로 */
export function defaultLayout(template: Template): "OVERLAY" | "SEPARATE" {
  return template === "FASHION_LOOK" ? "OVERLAY" : "SEPARATE";
}

export function separateScreens(genre: Genre | null): boolean { return genre === "APP"; }

/** 앱 장르는 사진과 글 따로만 고를 수 있다. */
export function layoutAvailable(genre: Genre | null, layout: AdOptions["textLayout"]): boolean {
  return !separateScreens(genre) || layout === "SEPARATE";
}
