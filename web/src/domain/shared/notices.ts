// 자동 검사를 끝까지 통과하지 못해 서버가 코드로 정리한 곳. 결과 화면에 묶어서 보여 준다.

export type CopyNotice = { kind?: "FIXED" | "DROPPED" | "CHECK" | "STYLE"; card?: number; slot?: string | null; text?: string | null; message?: string };

export type NoticeGroup = { kind: "CHECK" | "DROPPED" | "FIXED" | "STYLE"; title: string; items: CopyNotice[] };

/** 확인이 필요한 곳 → 뺀 카드 → 자동으로 고친 곳 → 다듬으면 좋은 문구 순서. 빈 묶음은 뺀다 */
export function noticeGroups(notices: CopyNotice[] | undefined): NoticeGroup[] {
  const titles = { CHECK: "확인이 필요한 곳", DROPPED: "뺀 카드", FIXED: "자동으로 고친 곳", STYLE: "다듬으면 좋은 문구" } as const;
  return (["CHECK", "DROPPED", "FIXED", "STYLE"] as const)
    .map((kind) => ({ kind, title: titles[kind], items: (notices ?? []).filter((n) => n.kind === kind) }))
    .filter((g) => g.items.length > 0);
}

const SLOT: Record<string, string> = { title: "제목", subtitle: "부제", body: "본문" };

/** 안내 위치: "3번 카드 본문", "캡션", "해시태그". 뺀 카드는 위치가 없다 */
export function noticePlace(n: CopyNotice): string {
  if (n.card) return `${n.card}번 카드${n.slot ? ` ${SLOT[n.slot] ?? n.slot}` : ""}`;
  if (n.slot === "caption") return "캡션";
  if (n.slot === "hashtags") return "해시태그";
  return "";
}
