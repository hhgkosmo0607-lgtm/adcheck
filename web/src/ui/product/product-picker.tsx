"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { collapse, COLLAPSED_PRODUCTS } from "@/domain/shared/collapse";
import { Button, cx, ErrorText, Input } from "@/ui/shared";
import type { ProductSummary } from "@/application/shared/types";
import { PriceInput } from "./price-input";

/**
 * 어떤 제품을 광고하나요? 이전에 광고한 제품은 사진·장점이 그대로 남아 있어 고르기만 하면 된다.
 * 처음이면 이름만 적으면 되고 가격·링크는 선택이다.
 */
export function ProductPicker({
  brandId,
  products,
  selectedId,
  selectedIds,
  onSelect,
  onCreated,
  onDeleted,
  startAdding = false,
}: {
  brandId: string;
  products: ProductSummary[];
  selectedId: string | null;
  selectedIds?: string[];
  onSelect: (id: string) => void;
  onCreated: (id: string) => void;
  /** 주면 각 제품 옆의 작은 ×로 목록에서 숨긴다. 지난 광고는 홈에 남는다. */
  onDeleted?: (id: string) => void;
  /** 처음부터 새 제품 입력 칸을 연다 (광고 만들기의 기본: 새 제품) */
  startAdding?: boolean;
}) {
  const repositories = useRepositories();
  const [open, setOpen] = useState(false);
  const [adding, setAdding] = useState(startAdding || products.length === 0);
  const [name, setName] = useState("");
  const [price, setPrice] = useState("");
  const [salesUrl, setSalesUrl] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  async function create(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const d = await repositories.product.create({ brandId }, { name: name.trim(), price: price.trim() || undefined, salesUrl: salesUrl.trim() || undefined });
      setAdding(false);
      setName("");
      setPrice("");
      setSalesUrl("");
      onCreated(d.product!.id!);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  async function remove(p: ProductSummary) {
    if (!repositories.browser.confirm(`'${p.name}'을(를) 목록에서 지울까요? 이 제품으로 만든 지난 광고는 홈에 남아요.`)) return;
    setError(null);
    try {
      await repositories.product.remove({ id: p.id! });
      onDeleted?.(p.id!);
    } catch (err) {
      setError(err);
    }
  }

  return (
    <div className="space-y-3">
      {products.length > 0 && (
        <div className="flex flex-wrap gap-2">
          {collapse(products, COLLAPSED_PRODUCTS, open, (p) => (selectedIds ? selectedIds.includes(p.id!) : selectedId === p.id)).shown.map((p) => (
            <div key={p.id} className={cx(
              "flex items-center rounded-xl border text-[15px] transition",
              (selectedIds ? selectedIds.includes(p.id!) : selectedId === p.id) ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface hover:border-accent",
            )}>
              <button type="button" aria-pressed={(selectedIds ? selectedIds.includes(p.id!) : selectedId === p.id)} aria-label={`${p.name} 선택`}
                onClick={() => { setAdding(false); onSelect(p.id!); }}
                className="flex items-center gap-2 rounded-xl py-1.5 pr-2 pl-1.5 text-left">
                {p.thumbnailUrl ? (
                  // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
                  <img src={p.thumbnailUrl} alt="" className="h-9 w-9 rounded-lg object-cover" />
                ) : <span className="h-9 w-9 rounded-lg bg-line" />}
                <span>
                  <span className="block font-semibold">{p.name}</span>
                  <span className={cx("block text-xs", (selectedIds ? selectedIds.includes(p.id!) : selectedId === p.id) ? "text-accent-strong/80" : "text-muted")}>
                    사진 {p.photoCount} · 사실 {p.factCount}
                  </span>
                </span>
              </button>
              {onDeleted && <button type="button" aria-label={`${p.name} 지우기`} title="제품 목록에서 지우기"
                onClick={() => void remove(p)}
                className={cx("mr-1 flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-lg leading-none", (selectedIds ? selectedIds.includes(p.id!) : selectedId === p.id) ? "text-accent-strong/70 hover:bg-accent/10 hover:text-accent-strong" : "text-muted hover:bg-bad/10 hover:text-bad")}>
                ×
              </button>}
            </div>
          ))}
          {products.length > COLLAPSED_PRODUCTS && (
            <button type="button" aria-expanded={open} onClick={() => setOpen(!open)} className="rounded-xl px-3 text-[15px] text-accent hover:underline">
              {open ? "접기" : `펼치기 +${collapse(products, COLLAPSED_PRODUCTS, false, (p) => (selectedIds ? selectedIds.includes(p.id!) : selectedId === p.id)).hidden}`}
            </button>
          )}
          {!adding && (
            <button
              type="button"
              onClick={() => setAdding(true)}
              className="rounded-xl border border-dashed border-line px-4 text-[15px] text-muted hover:border-accent hover:text-ink"
            >
              + 새 제품
            </button>
          )}

        </div>
      )}
      <ErrorText error={error} />
      {adding && (
        <form onSubmit={create} className="space-y-2 rounded-xl border border-line p-3">
          <Input required maxLength={80} placeholder="제품 이름 (예: 데일리 텀블러 480ml)" value={name} onChange={(e) => setName(e.target.value)} />
          <div className="grid gap-2 sm:grid-cols-2">
            <PriceInput placeholder="가격 (선택)" value={price} onChange={setPrice} />
            <Input type="url" maxLength={500} placeholder="판매 링크 (선택)" value={salesUrl} onChange={(e) => setSalesUrl(e.target.value)} />
          </div>
          <div className="flex gap-2">
            <Button type="submit" busy={busy} disabled={!name.trim()}>
              이 제품으로
            </Button>
            {products.length > 0 && (
              <Button type="button" variant="ghost" onClick={() => setAdding(false)}>
                취소
              </Button>
            )}
          </div>
        </form>
      )}
    </div>
  );
}
