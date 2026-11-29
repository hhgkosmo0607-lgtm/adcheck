"use client";

import { usePathname } from "next/navigation";
import { useCredits } from "@/application/account/use-credits";
import { creditsHint, creditsView } from "@/domain/account/credits";

/** 왼쪽 메뉴의 "이번 달 남은 횟수". 화면을 옮길 때마다 다시 읽는다. 못 읽으면 보이지 않는다. */
export function CreditsMeter() {
  const pathname = usePathname();
  const { data } = useCredits([pathname]);
  if (!data) return null;
  const view = creditsView(data);
  return (
    <div className="mx-1 mb-3 rounded-lg border border-line bg-surface px-3 py-2.5" title={creditsHint}>
      <p className="text-sm font-bold text-ink">{view.title}</p>
      <div className="mt-1.5 h-1.5 overflow-hidden rounded-full bg-line" aria-hidden="true">
        <div className="h-full rounded-full bg-accent" style={{ width: `${Math.round(view.ratio * 100)}%` }} />
      </div>
      <p className="mt-1.5 text-xs text-muted">{view.detail}</p>
      {view.empty && <p className="mt-1 text-xs text-muted">다음 달 1일에 다시 채워져요.</p>}
    </div>
  );
}
