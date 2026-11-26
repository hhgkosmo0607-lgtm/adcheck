import type { AdMode, Genre, LookValue, Template } from "./types";
import { isMixed, isPhotoOnly, minimumCards, photoOnlyCards } from "./composition";
import { lookSummary } from "./look";

export type CreateSummaryInput = {
  brandName: string;
  productNames: string[];
  mode: AdMode;
  topic: string;
  content: string;
  genre: Genre | null;
  template: Template;
  count: number | null;
  mixedCount: number;
  photoCount: number;
  look: LookValue;
  ready: boolean;
  creativeProblem: string | null;
  templateProblem: string | null;
  target: string;
  uploading: boolean;
};

/** 현재 제작 상태를 요약한다. 준비 검사의 결과를 그대로 받아 안내와 버튼에 함께 쓴다. */
export function createSummary(v: CreateSummaryInput) {
  const problem = v.mode === "PRODUCTS" && v.productNames.length === 0 ? "제품을 골라 주세요"
    : v.mode === "TOPIC" && !v.topic.trim() ? "주제를 적어 주세요"
    : v.mode === "TOPIC" && !v.content.trim() ? "내용과 참고 자료를 적어 주세요"
    : !v.genre ? "장르를 골라 주세요"
    : !v.ready ? "제품별 특징과 근거를 남겨주세요"
    : v.creativeProblem || v.templateProblem;
  const cards = isPhotoOnly(v.template) ? photoOnlyCards(v.photoCount)
    : isMixed(v.template) ? v.mixedCount
    : v.count === null ? null : Math.max(v.count, minimumCards(v.template, v.mode, v.productNames.length));
  return {
    brand: v.brandName,
    products: v.productNames.length ? `${v.productNames.join(", ")} (${v.productNames.length}개)` : v.mode === "TOPIC" ? "관련 제품 없음" : "선택 전",
    topic: v.mode === "TOPIC" ? v.topic.trim() || "입력 전" : null,
    genre: v.genre,
    template: v.template,
    cards: cards === null ? isPhotoOnly(v.template) ? "사진 2장 이상 필요" : "추천" : `${v.count === null && !isPhotoOnly(v.template) ? "추천 · " : ""}${cards}장`,
    target: v.target.trim() || "누구나",
    look: lookSummary(v.look),
    problem,
    label: problem ?? (v.mode === "TOPIC" ? "주제 정보글 만들기" : `광고 만들기 · 제품 ${v.productNames.length}개`),
    disabled: !!problem || !v.ready || v.uploading,
    photoNotice: (v.productNames.length > 0 || v.mode === "TOPIC") && v.photoCount === 0,
  };
}

export type CreateSummaryValue = ReturnType<typeof createSummary>;
