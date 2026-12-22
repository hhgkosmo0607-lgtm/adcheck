/** 서버 타입과 구조가 같은 업무 값. 생성 API 타입에는 기대지 않는다. */
export type Genre = "FASHION" | "GOODS" | "APP" | "BEAUTY" | "FOOD" | "MUSIC" | "PERSON";
export type Template = "PRODUCT_INTRO" | "FASHION_LOOK" | "APP_SHOWCASE" | "INFO" | "PHOTO_ONLY" | "MIXED";
export type Goal = "AWARENESS" | "INTEREST" | "PURCHASE" | "EVENT";
export type AdMode = "PRODUCTS" | "TOPIC";
/** color가 빈 문자열이면 서버가 표지 사진에서 색을 뽑는다. */
export type CardStyle = "AUTO" | "CLEAN" | "PREMIUM" | "BOLD" | "CASUAL" | "EMOTIONAL";
export type LookValue = { cardStyle?: CardStyle; tone: string; honorific: boolean; emoji: boolean; color: string };
export type AdOptions = {
  photoUse: "AUTO" | "ALL";
  textLayout: "AUTO" | "OVERLAY" | "SEPARATE";
  showPrice: boolean;
  cutout: boolean;
};
export type BrandDefaults = {
  tone?: { personality?: string; honorific?: boolean; emoji?: boolean };
  design?: { cardStyle?: string; photoUse?: AdOptions["photoUse"]; textLayout?: AdOptions["textLayout"]; showPrice?: boolean };
};
