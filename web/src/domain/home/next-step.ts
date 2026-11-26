// 홈 화면: 내 저장소 흐름에서 다음에 할 일 하나를 고른다.
// 제품 없음 → 저장소에 제품 추가 / 확정 사실 없음 → 사실 넣기 / 확정 대기 있음 → 확인하기 / 준비됨 → 만들기.

export type HomeStep = "product" | "facts" | "pending" | "make";

export interface HomeProduct {
  id: string;
  name?: string | null;
  /** 확정된 사실 수 */
  confirmed: number;
  /** 확정 대기 사실 수 */
  pending: number;
}

export interface HomeNext {
  step: HomeStep;
  title: string;
  body: string;
  cta: string;
  href: string;
}

/** 다음 할 일. 확정 대기는 확정 사실이 있든 없든 먼저 확인하게 한다 (둘 다 그 제품의 사실 목록으로 간다) */
export function nextStep(products: readonly HomeProduct[]): HomeNext {
  if (products.length === 0) {
    return { step: "product", title: "저장소에 제품을 추가해 주세요", body: "제품마다 자료를 넣어 두면 사실 목록이 만들어지고, 그 사실로 글을 만들어요.", cta: "제품 추가하기", href: "/store" };
  }
  const waiting = products.find(p => p.pending > 0);
  if (waiting) {
    return {
      step: "pending",
      title: `확정을 기다리는 사실이 ${waiting.pending}개 있어요`,
      body: `‘${waiting.name ?? "제품"}’의 자료에서 뽑은 사실이에요. 확정한 사실만 글에 들어가요.`,
      cta: "확인하기", href: `/products/${waiting.id}?tab=facts`,
    };
  }
  const ready = products.find(p => p.confirmed > 0);
  if (!ready) {
    const first = products[0];
    return { step: "facts", title: "사실을 넣어 주세요", body: "문서를 올리거나 판매 링크에서 가져오거나 직접 적을 수 있어요. 글에는 여기 있는 사실만 써요.", cta: "사실 넣으러 가기", href: `/products/${first.id}?tab=facts` };
  }
  return { step: "make", title: "만들 준비가 됐어요", body: "제품을 고르고, 넣을 사실과 결과물을 정하면 돼요.", cta: "만들기", href: "/make" };
}

/** 처음 쓰는 사람에게 보이는 순서 (아무것도 만들지 않았을 때만) */
export const HOME_STEPS: { step: HomeStep; title: string }[] = [
  { step: "product", title: "저장소에 제품 추가" },
  { step: "facts", title: "사실 넣기" },
  { step: "pending", title: "뽑은 사실 확인" },
  { step: "make", title: "만들기" },
];

/** 안내 목록에서 각 단계의 상태: 끝남·지금 할 일·아직 */
export function stepState(step: HomeStep, current: HomeStep): "done" | "now" | "later" {
  const order = HOME_STEPS.map(s => s.step);
  const at = order.indexOf(step), now = order.indexOf(current);
  return at < now ? "done" : at === now ? "now" : "later";
}

/** 여러 제품의 글 목록을 합쳐 최근 것부터 limit개. 만든 때가 없는 것은 뒤로 */
export function recentFirst<T extends { createdAt?: string | null }>(items: readonly T[], limit: number): T[] {
  const time = (item: T) => {
    const t = item.createdAt ? Date.parse(item.createdAt) : NaN;
    return Number.isNaN(t) ? -Infinity : t;
  };
  return [...items].sort((a, b) => time(b) - time(a)).slice(0, limit);
}
