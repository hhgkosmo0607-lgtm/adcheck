"use client";

import { needsShopChoice } from "@/domain/shop/shop";

/**
 * 지금 브랜드를 고르는 작은 칸. 브랜드가 하나뿐이면 아무것도 그리지 않는다.
 * 고른 브랜드는 이 브라우저에 기억된다 (application/shared/use-shop.ts).
 */
export function ShopSwitcher({ shops, shopId, onChoose }: { shops: { id?: string; name?: string }[]; shopId: string | null; onChoose: (id: string) => void }) {
  if (!needsShopChoice(shops)) return null;
  return (
    <label className="flex min-w-0 items-center gap-2 text-sm">
      <span className="shrink-0 font-semibold text-muted">브랜드</span>
      <select value={shopId ?? ""} onChange={e => onChoose(e.target.value)}
        className="min-h-10 min-w-0 max-w-56 truncate rounded-lg border border-line bg-surface py-1.5 pr-8 pl-3 text-[15px] font-semibold hover:border-muted/50">
        {shops.map(s => <option key={s.id} value={s.id}>{s.name}</option>)}
      </select>
    </label>
  );
}
