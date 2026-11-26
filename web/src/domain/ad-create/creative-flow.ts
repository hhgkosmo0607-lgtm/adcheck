import type { CreativeDirection } from "./creative-choice";

/** 예시를 고르면 직접 구성 대신 쓰는 카드 흐름. 서버 CardFlow와 순서를 맞춘다. */
export const CREATIVE_FLOW: Readonly<Record<CreativeDirection, string>> = {
  PHOTO: "표지 → 제품 → 사진 장면들 → 구매",
  FEATURE: "표지 → 특징 하나씩 → 정리 → 구매",
  LIFESTYLE: "표지(사용 장면) → 장면 속 특징 → 쓰는 법 → 구매",
  COMPARISON: "표지 → 비교 기준 → 제품별 대조 → 상황별 선택 → 구매",
  REVIEW: "표지 → 후기 인용 → 관련 특징 → 구매",
  OFFER: "표지 → 혜택 조건 → 조건·특징 → 구매",
};
