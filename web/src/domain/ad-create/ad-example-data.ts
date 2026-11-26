import type { Genre, Template } from "./types";

/** 가상 브랜드 광고 예시. 실물 사진은 Pexels, 문구는 예시용으로 미리 작성한다. */
export type ExampleGenre = "GOODS" | "FASHION" | "BEAUTY" | "APP";
export type ExampleCopy = { title: string; body: string; label: string };
export type ExampleSeries = {
  brand: string;
  product: string;
  ink: string;
  paper: string;
  photos: [string, string, string];
  /** 사진만 구성은 글을 미리 쓰지 않고 브랜드·제품명만 보여 준다 */
  copies: Record<Exclude<Template, "PHOTO_ONLY" | "MIXED">, [ExampleCopy, ExampleCopy, ExampleCopy]>;
};

export const AD_EXAMPLES: Record<ExampleGenre, ExampleSeries> = {
  GOODS: {
    brand: "하루공방", product: "데일리 화이트 머그", ink: "#3e332b", paper: "#f5f0e8",
    photos: ["/examples/photos/goods-1.jpg", "/examples/photos/goods-2.jpg", "/examples/photos/goods-3.jpg"],
    copies: {
      PRODUCT_INTRO: [
        { title: "하얀 도자기\n데일리 머그", body: "아침 식탁에 커피 한 잔을 놓아요", label: "제품 소개" },
        { title: "한 잔에\n350ml", body: "일하다 쉬는 시간에 차를 넉넉히 담아요", label: "디테일" },
        { title: "내 책상에\n놓을 한 잔", body: "크기와 색을 확인하고 골라 보세요", label: "구매 안내" },
      ],
      FASHION_LOOK: [
        { title: "식탁에 어울리는\n흰색 머그", body: "색이 다른 접시 옆에도 함께 놓아요", label: "라이프스타일" },
        { title: "둥근 손잡이", body: "아침에 따뜻한 차를 담아 들어요", label: "디테일" },
        { title: "오늘 쓸 컵을\n고르는 시간", body: "원하는 크기와 관리 방법을 확인해요", label: "컬렉션" },
      ],
      APP_SHOWCASE: [
        { title: "식기세척기\n사용 가능", body: "저녁 설거지를 다른 그릇과 함께 끝내요", label: "사용 안내" },
        { title: "350ml\n도자기 머그", body: "책상에서 마실 커피를 한 번에 담아요", label: "선택 과정" },
        { title: "매일 쓸 컵을\n골라요", body: "제품 설명에서 크기와 관리 방법을 확인해요", label: "다음 행동" },
      ],
      INFO: [
        { title: "머그 선택 기준\n크기와 손잡이", body: "평소 마시는 양을 먼저 떠올려요", label: "선택 가이드" },
        { title: "식기세척기\n사용 가능", body: "저녁 설거지를 다른 그릇과 함께 끝내요", label: "알아두기" },
        { title: "내 생활에\n맞는 한 잔", body: "제품 정보에서 사용 안내를 확인해요", label: "제품 연결" },
      ],
    },
  },
  FASHION: {
    brand: "포근", product: "청키 니트 컬렉션", ink: "#443327", paper: "#f0e7d9",
    photos: ["/examples/photos/fashion-1.jpg", "/examples/photos/fashion-2.jpg", "/examples/photos/fashion-3.jpg"],
    copies: {
      PRODUCT_INTRO: [
        { title: "굵은 짜임의\n청키 니트", body: "쌀쌀한 아침에 한 벌 꺼내 입어요", label: "제품 소개" },
        { title: "울 70%\n혼방 소재", body: "산책을 나설 때 겉옷 안에 받쳐 입어요", label: "소재" },
        { title: "내 옷장에\n더할 한 벌", body: "색과 사이즈를 확인하고 골라 보세요", label: "구매 안내" },
      ],
      FASHION_LOOK: [
        { title: "굵은 짜임\n청키 니트", body: "주말에 자주 입는 바지와 함께 입어요", label: "오늘의 룩" },
        { title: "울 70%\n혼방 니트", body: "바람이 차가운 날 겉옷 안에 받쳐요", label: "룩·디테일" },
        { title: "이번 주말에\n입을 한 벌", body: "옷장에 있는 바지와 맞춰 색을 골라 보세요", label: "컬렉션" },
      ],
      APP_SHOWCASE: [
        { title: "니트 고르기\n색과 치수", body: "자주 입는 옷을 옆에 두고 비교해요", label: "선택 안내" },
        { title: "기장\n68cm", body: "집에 있는 상의와 길이를 나란히 재봐요", label: "확인 과정" },
        { title: "내게 맞는\n니트를 골라요", body: "제품 설명에서 소재와 사이즈를 확인해요", label: "다음 행동" },
      ],
      INFO: [
        { title: "니트 선택 기준\n소재와 관리", body: "자주 입을 계절부터 생각해요", label: "니트 가이드" },
        { title: "단독 손세탁\n관리 안내", body: "집에서 관리하기 편한지 미리 읽어봐요", label: "알아두기" },
        { title: "매일 입을\n한 벌 고르기", body: "소재와 치수를 확인하고 골라 보세요", label: "제품 연결" },
      ],
    },
  },
  BEAUTY: {
    brand: "결", product: "데일리 오일 컬렉션", ink: "#5f303e", paper: "#f7eee8",
    photos: ["/examples/photos/beauty-1.jpg", "/examples/photos/beauty-2.jpg", "/examples/photos/beauty-3.jpg"],
    copies: {
      PRODUCT_INTRO: [
        { title: "매일 쓰는\n30ml 오일", body: "세안 뒤 바르는 순서를 정해요", label: "제품 소개" },
        { title: "세안 후\n2~3방울", body: "저녁에 씻고 난 뒤 조금씩 덜어 써요", label: "제품 디테일" },
        { title: "내 루틴에\n맞는 한 병", body: "전성분과 사용 안내를 확인해요", label: "구매 안내" },
      ],
      FASHION_LOOK: [
        { title: "데일리 오일\n30ml", body: "저녁 세안 뒤에 꺼내 써요", label: "루틴의 장면" },
        { title: "한 번에\n2~3방울", body: "손에 조금씩 덜어 바르는 양을 맞춰요", label: "제형·디테일" },
        { title: "매일 쓰는\n제품 고르기", body: "성분과 사용 순서를 읽고 골라 보세요", label: "컬렉션" },
      ],
      APP_SHOWCASE: [
        { title: "사용 전 확인\n전성분과 기한", body: "평소 피하는 성분이 있는지 읽어봐요", label: "사용 안내" },
        { title: "세안 후\n2~3방울", body: "바르는 순서에 맞춰 조금씩 덜어 써요", label: "확인 과정" },
        { title: "내게 맞는\n사용 순서", body: "제품 설명에서 사용량을 확인해요", label: "다음 행동" },
      ],
      INFO: [
        { title: "화장품 선택 기준\n성분과 사용 기한", body: "평소 피하는 성분부터 살펴봐요", label: "제품 선택 가이드" },
        { title: "보관 안내\n직사광선 피하기", body: "볕이 들지 않는 자리에 두고 써요", label: "알아두기" },
        { title: "매일 쓰기 전\n한 번 더 확인", body: "전성분과 제품별 사용 안내를 읽어봐요", label: "제품 연결" },
      ],
    },
  },
  APP: {
    brand: "모아", product: "생활 기록 앱", ink: "#23384d", paper: "#edf2f5",
    photos: ["/examples/photos/app-1.jpg", "/examples/photos/app-2.jpg", "/examples/photos/app-3.jpg"],
    copies: {
      PRODUCT_INTRO: [
        { title: "할 일과 메모를\n한곳에 기록", body: "출근 전에 오늘 할 일을 적어요", label: "서비스 소개" },
        { title: "날짜별로\n모으는 기록", body: "지난주에 남긴 생각을 다시 찾아봐요", label: "기능 소개" },
        { title: "오늘부터\n한 줄씩", body: "첫 메모를 남기고 기록을 시작해요", label: "체험 안내" },
      ],
      FASHION_LOOK: [
        { title: "사진과 함께\n남기는 기록", body: "주말에 다녀온 곳을 메모해요", label: "사용 장면" },
        { title: "날짜별\n기록 모음", body: "지난 여행에서 적은 식당 이름을 찾아요", label: "라이프스타일" },
        { title: "매일 한 줄\n기록하는 습관", body: "오늘 기억할 일을 남겨 보세요", label: "서비스 연결" },
      ],
      APP_SHOWCASE: [
        { title: "할 일과 메모를\n한 화면에", body: "아침에 적어 둔 약속을 나가기 전에 확인해요", label: "오늘의 고민" },
        { title: "날짜별로\n모으는 기록", body: "일주일 동안 떠오른 생각을 다시 읽어요", label: "핵심 기능" },
        { title: "작은 기록부터\n시작해요", body: "첫 메모에 오늘 할 일을 적어 보세요", label: "체험 안내" },
      ],
      INFO: [
        { title: "기록 습관\n한 줄부터", body: "오늘 기억하고 싶은 일을 적어요", label: "기록 가이드" },
        { title: "날짜와 함께\n남기는 메모", body: "지난 일을 떠올릴 때 그날의 글을 읽어요", label: "알아두기" },
        { title: "오늘의 일을\n기록해요", body: "첫 메모를 남기고 기록을 시작해요", label: "서비스 연결" },
      ],
    },
  },
};

export function exampleGenre(genre: Genre | null, template: Template): ExampleGenre {
  if (genre && genre in AD_EXAMPLES) return genre as ExampleGenre;
  return template === "FASHION_LOOK" ? "FASHION" : template === "APP_SHOWCASE" ? "APP" : "GOODS";
}

/** 구성별 예시 문구. 사진만 구성은 쓰지 않는 문구라 소개형 문구를 빌려 둔다 */
export function exampleCopies(series: ExampleSeries, template: Template): [ExampleCopy, ExampleCopy, ExampleCopy] {
  return series.copies[template === "PHOTO_ONLY" || template === "MIXED" ? "PRODUCT_INTRO" : template];
}
