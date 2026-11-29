/**
 * 이번 달 제작 크레딧. 블로그 글·상세페이지·인스타 광고를 하나 만들 때마다 1개 쓰고, 만들다 실패하면 돌려받는다.
 * 요금제 판단·안내 문구는 이곳에서만 한다 (화면은 값을 비교하지 않는다).
 */
export type Credits = {
  plan?: string;
  month?: string;
  allowance?: number;
  extra?: number;
  used?: number;
  remaining?: number;
};

export function remainingCredits(c: Credits): number {
  return Math.max(0, c.remaining ?? 0);
}

export function outOfCredits(c: Credits): boolean {
  return remainingCredits(c) === 0;
}

function total(c: Credits): number {
  return (c.allowance ?? 0) + (c.extra ?? 0);
}

export function planLabel(c: Credits): string {
  return c.plan === "PAID" ? "유료" : "무료";
}

/** 왼쪽 메뉴 등에 보일 한 줄 */
export function creditsView(c: Credits): { title: string; detail: string; empty: boolean; ratio: number } {
  const left = remainingCredits(c);
  const all = total(c);
  return {
    title: `이번 달 남은 횟수 ${left}번`,
    detail: `${planLabel(c)} · ${all}번 중 ${Math.min(c.used ?? 0, all)}번 씀`,
    empty: left === 0,
    ratio: all > 0 ? Math.min(1, left / all) : 0,
  };
}

/** 다 썼을 때 보일 말. 서버가 거절할 때의 말과 같다 */
export function outOfCreditsMessage(c: Credits): string {
  return `이번 달 만들 수 있는 횟수(${total(c)}번)를 모두 썼어요. 다음 달 1일에 다시 채워져요`;
}

/**
 * 결과물을 count개 만들 수 있는지. 안 되면 그 까닭(쉬운 말), 되면 null.
 * 크레딧을 못 읽었으면(null) 막지 않는다. 서버가 다시 확인한다.
 */
export function creditsProblem(c: Credits | null | undefined, count: number): string | null {
  if (!c || count <= 0) return null;
  const left = remainingCredits(c);
  if (left === 0) return outOfCreditsMessage(c);
  if (left < count) return `이번 달 남은 횟수가 ${left}번이에요. 결과물을 ${left}개까지 골라 주세요`;
  return null;
}

export const creditsHint = "블로그 글·상세페이지·인스타 광고를 하나 만들 때마다 1번 써요. 만들다 실패하면 돌려받아요.";
