import type { ExampleGenre } from "./ad-example-data";

/** 자료를 모두 넣은 혼합형 9장의 순서와 모양. */
export const MIXED_EXAMPLES = [
  { id: "COVER", name: "표지" },
  { id: "FEATURE", name: "특징 1 · 소개형" },
  { id: "PHOTO", name: "사진 · 글 없이" },
  { id: "INFO_FEATURE", name: "특징 2 · 정보형" },
  { id: "LIFESTYLE", name: "생활 장면" },
  { id: "LOOK_FEATURE", name: "특징 3 · 룩북형" },
  { id: "DETAILS", name: "제품 상세 정보" },
  { id: "REVIEW", name: "실제 후기 중심으로" },
  { id: "OFFER", name: "가격과 혜택을 분명하게" },
] as const;
export type MixedExampleKind = (typeof MIXED_EXAMPLES)[number]["id"];

/**
 * "예시로 고르기" 카드에 쓰는 방향별 예시 문구. 가상 브랜드(ad-example-data)와 같은 제품을 쓴다.
 * 실제 광고·후기를 가져오지 않고 예시용으로 미리 쓴 값이다.
 */
export type CreativeExampleCopy = {
  photo: { label: string; title: string };
  feature: { label: string; title: string; body: string; proof: string };
  infoFeature: { title: string; body: string };
  lookFeature: { title: string; body: string };
  lifestyle: { label: string; title: string };
  /** 상세 정보 표: 실제 카드처럼 항목·내용 2열 (입력한 그대로 들어감) */
  details: { title: string; rows: [string, string][] };
  review: { quote: string; source: string };
  offer: { title: string; regular: string; sale: string; badge: string; terms: string; action: string };
};

export const CREATIVE_EXAMPLE_COPY: Record<ExampleGenre, CreativeExampleCopy> = {
  GOODS: {
    infoFeature: { title: "도자기로 빚은 잔", body: "따뜻한 차를 담고, 식탁에 잠깐 더 머물러요" },
    lookFeature: { title: "식기세척기도 가능해요", body: "커피를 다 마시면 다른 그릇과 함께 넣어요" },
    photo: { label: "DAILY MUG", title: "커피 한 잔 들고\n잠깐 쉬어 가요" },
    feature: { label: "특징", title: "350ml 한 잔", body: "책상에서 쉬는 시간, 차를 넉넉히 따라요", proof: "근거 · 제품 표기" },
    lifestyle: { label: "MORNING", title: "바쁜 아침에도\n앉아서 한 잔해요" },
    details: { title: "내 식탁에\n맞는지 살펴요", rows: [["용량", "350ml"], ["무게", "320g"], ["소재", "도자기"], ["관리", "식기세척기 사용 가능"]] },
    review: { quote: "손잡이가 편해서\n매일 이 컵만 써요", source: "가상 구매자 후기 · 예시" },
    offer: { title: "내일 아침도 이 잔에 마셔요", regular: "18,000원", sale: "14,400원", badge: "20%", terms: "10/31까지 · 1인 1회", action: "첫 구매 20%로 담아요" },
  },
  FASHION: {
    infoFeature: { title: "68cm로 내려오는 밑단", body: "바지 위로 툭 꺼내 입고 산책을 나가요" },
    lookFeature: { title: "어깨선 52cm", body: "약속 있는 날, 셔츠 위에 겹쳐 입어요" },
    photo: { label: "FW COLLECTION", title: "산책 나갈 때\n손이 가는 니트예요" },
    feature: { label: "소재", title: "울 70% 혼방", body: "바람 부는 날, 코트 안에 한 겹 더 입어요", proof: "근거 · 혼용률 표기" },
    lifestyle: { label: "WEEKEND", title: "주말엔 니트로\n한 바퀴 더" },
    details: { title: "내 옷과 함께\n입을지 살펴요", rows: [["소재", "울 70% · 나일론 30%"], ["기장", "68cm"], ["어깨", "52cm"], ["세탁", "단독 손세탁"]] },
    review: { quote: "주말에 자주 입는\n바지와 잘 어울려요", source: "가상 구매자 후기 · 예시" },
    offer: { title: "이번 주말에 입고 나가요", regular: "89,000원", sale: "71,200원", badge: "20%", terms: "11/3까지 · 전 색상", action: "전 색상 20%로 골라요" },
  },
  BEAUTY: {
    infoFeature: { title: "한 병에 30ml", body: "화장대에 두고 저녁 세안 뒤 꺼내 써요" },
    lookFeature: { title: "오일 제형", body: "바쁜 하루 끝, 손끝에 덜어 천천히 펴 발라요" },
    photo: { label: "DAILY OIL", title: "씻고 나온 저녁\n나를 챙기는 시간이에요" },
    feature: { label: "사용량", title: "한 번에 2~3방울", body: "잠들기 전, 몇 방울로 저녁 관리를 마쳐요", proof: "근거 · 제품 표기" },
    lifestyle: { label: "NIGHT ROUTINE", title: "불 끄기 전\n세 방울을 덜어요" },
    details: { title: "내 저녁 관리에\n더할지 살펴요", rows: [["용량", "30ml"], ["제형", "오일"], ["사용", "세안 후 2~3방울"], ["보관", "직사광선을 피해 보관"]] },
    review: { quote: "향이 은은해서\n밤마다 쓰게 돼요", source: "가상 구매자 후기 · 예시" },
    offer: { title: "오늘 밤부터 챙겨 발라요", regular: "32,000원", sale: "32,000원", badge: "1+1", terms: "10/31까지 · 한정 수량", action: "1+1으로 담아요" },
  },
  FOOD: {
    infoFeature: { title: "볶은 보리 한 가지", body: "원재료를 살핀 뒤 구수한 향을 즐겨요" },
    lookFeature: { title: "따뜻한 물에 3분", body: "티백을 꺼내고 한 모금씩 마셔요" },
    photo: { label: "BARLEY TEA", title: "둘이서 한 잔씩\n구수한 보리차" },
    feature: { label: "포장", title: "한 봉씩 따로 담았어요", body: "출근길 가방에 오늘 마실 차를 챙겨요", proof: "근거 · 제품 포장" },
    lifestyle: { label: "TEA TIME", title: "오후에 잠깐\n차 한 잔 할까요" },
    details: { title: "한 상자에\n무엇이 들었나요", rows: [["원재료", "볶은 보리"], ["구성", "티백 20개"], ["포장", "개별 포장"], ["보관", "건조한 곳에 보관"]] },
    review: { quote: "한 봉씩 챙겨서\n회사에서 마셔요", source: "가상 구매자 후기 · 예시" },
    offer: { title: "오후에 마실 차를 골라요", regular: "10,000원", sale: "8,000원", badge: "20%", terms: "10/31까지 · 첫 구매", action: "한 상자 담아 보세요" },
  },
  APP: {
    infoFeature: { title: "메모마다 사진 10장", body: "여행지에서 찍은 사진을 그날 메모에 붙여요" },
    lookFeature: { title: "플러스 자동 백업", body: "휴대폰을 바꾼 뒤에도 적어 둔 생각을 꺼내요" },
    photo: { label: "MOA", title: "문득 떠오른 생각\n잊기 전에 적어요" },
    feature: { label: "기능", title: "날짜별 기록", body: "지난주 회의에서 적은 할 일을 다시 찾아요", proof: "근거 · 앱 화면" },
    lifestyle: { label: "DAILY LOG", title: "떠오르면 바로\n한 줄 남겨요" },
    details: { title: "나에게 맞는\n요금으로 골라요", rows: [["지원", "iOS · Android"], ["요금", "무료 · 플러스 월 4,900원"], ["백업", "플러스 자동 백업"], ["언어", "한국어"]] },
    review: { quote: "할 일과 메모가\n한 화면이라 편해요", source: "가상 이용자 후기 · 예시" },
    offer: { title: "오늘 떠오른 생각부터 남겨요", regular: "4,900원", sale: "0원", badge: "무료", terms: "신규 가입 · 언제든 해지", action: "첫 달 무료로 시작해요" },
  },
};
