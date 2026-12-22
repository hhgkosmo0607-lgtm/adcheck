import type { Genre } from "./types";

const TARGET_SUGGESTIONS = {
  FASHION: [
    "출근 준비로 바쁜 30대 직장인",
    "매일 입을 옷을 편하게 고르고 싶은 사람",
    "주말 나들이 옷을 찾는 20대",
    "오래 입을 기본 옷을 찾는 사람",
  ],
  GOODS: [
    "자취를 시작한 20대",
    "좁은 집을 알뜰하게 쓰고 싶은 사람",
    "집안일에 쓰는 시간을 줄이고 싶은 직장인",
    "매일 쓰는 물건을 오래 쓰고 싶은 사람",
  ],
  BEAUTY: [
    "아침 화장 시간을 줄이고 싶은 직장인",
    "외출할 때 간편하게 피부를 관리하고 싶은 사람",
    "처음으로 화장품을 직접 고르는 20대",
    "여행 짐을 가볍게 챙기고 싶은 사람",
  ],
  FOOD: [
    "바쁜 아침에 간편한 식사를 찾는 직장인",
    "아이와 함께 먹을 간식을 고르는 부모",
    "혼자 먹기 좋은 소포장 식품을 찾는 사람",
    "원재료와 영양정보를 꼼꼼히 살피는 사람",
  ],
  APP: [
    "반복 업무를 줄이고 싶은 직장인",
    "공부 계획을 꾸준히 지키고 싶은 학생",
    "브랜드 일을 혼자 챙기는 사장님",
    "가족과 일정을 함께 관리하고 싶은 사람",
  ],
} as const;

/** 제안만 보여주며 입력 기본값으로 쓰지 않는다. 준비 중 장르는 제안하지 않는다. */
export function targetSuggestions(genre: Genre | null): readonly string[] {
  if (!genre || !(genre in TARGET_SUGGESTIONS)) return [];
  return TARGET_SUGGESTIONS[genre as keyof typeof TARGET_SUGGESTIONS];
}
