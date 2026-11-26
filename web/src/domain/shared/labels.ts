// 화면 표시용 한국어 이름. 값 자체는 백엔드 enum과 같다.
export const GOAL: Record<string, string> = { AWARENESS: "인지", INTEREST: "관심", PURCHASE: "구매", EVENT: "이벤트" };
export const TEMPLATE: Record<string, string> = {
  PRODUCT_INTRO: "제품 소개형",
  INFO: "정보형",
  FASHION_LOOK: "룩북형",
  APP_SHOWCASE: "서비스 소개형",
  PHOTO_ONLY: "사진형",
  MIXED: "혼합형",
};
export const STAGE: Record<string, string> = {
  PLAN: "기획",
  COPY: "카피",
  REVIEW: "법규 검수",
  PHOTO: "사진 고르기",
  DESIGN: "디자인",
  RENDER: "렌더링",
  PUBLISH: "게시",
};
export const STATUS: Record<string, string> = {
  NEEDS_INPUT: "확인 대기",
  QUEUED: "제작 대기",
  RUNNING: "제작 중",
  DONE: "완료",
  FAILED: "실패",
};
export const FIELD: Record<string, string> = {
  BRAND: "브랜드",
  GOAL: "목적",
  TEMPLATE: "카드 틀",
  KEY_MESSAGE: "핵심 메시지",
  EVIDENCE: "근거",
  TARGET: "타깃",
  TONE: "말투",
  NOTES: "참고 사항",
};
export const CARD_ROLE: Record<string, string> = {
  COVER: "표지",
  PROBLEM: "고민",
  PRODUCT: "제품 등장",
  BENEFIT: "장점",
  HOW_TO: "사용법",
  KNOWLEDGE: "지식",
  BRIDGE: "제품 연결",
  CRITERION: "비교 기준",
  COMPARE: "같은 기준 대조",
  QUOTE: "후기 인용",
  SCENE: "생활 장면",
  SPEC: "상세 정보",
  TERMS: "혜택 조건",
  PHOTO: "사진",
  CTA: "구매 안내",
};

export const TEMPLATE_HINT: Record<string, string> = {
  MIXED: "표지 → 특징(소개) → 사진 → 특징(정보) → 생활 장면 → 특징(룩북) → 상세 정보 → 후기·혜택 → 구매",
  PRODUCT_INTRO: "표지 → 고민 → 제품 → 장점 3개 → 사용법 → 구매 (8장)",
  INFO: "알아두면 좋은 정보 4가지 → 제품 연결 → 구매 (7장)",
  FASHION_LOOK: "표지 → 룩·핏 → 소재 → 디테일 → 사이즈·컬러 → 구매 (6장, 사진 위주)",
  APP_SHOWCASE: "표지 → 문제 → 해결 화면 → 기능 3개 → 체험 (7장, 화면 캡처)",
  PHOTO_ONLY: "표지(브랜드·제품명) → 사진만 (사진 수만큼, 2~10장)",
};

/** 목적에 맞는 구성 추천 (서버 TemplateType.recommendFor와 같은 규칙) */
export function recommendTemplate(goal: string): "PRODUCT_INTRO" | "INFO" {
  return goal === "INTEREST" ? "INFO" : "PRODUCT_INTRO";
}

/** 버전이 생긴 방법 */
export const ORIGIN: Record<string, string> = {
  GENERATE: "AI 제작",
  EDIT: "직접 고침",
  REWRITE: "AI 다시 쓰기",
  RESTORE: "되돌림",
  PHOTO: "사진 바꿈",
};
