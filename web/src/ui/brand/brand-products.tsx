"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import type { ProductSummary } from "@/application/shared/types";
import { displayPrice } from "@/domain/product/price";
import { Button, Chip, ErrorText, Input } from "@/ui/shared";

/** 브랜드의 제품 목록과 "제품 추가". 추가하면 바로 그 제품의 저장소로 간다. */
export function BrandProducts({ brandId, products }: { brandId: string; products: ProductSummary[] }) {
  const repositories = useRepositories();
  const router = useRouter();
  const [adding, setAdding] = useState(false);
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  async function create(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const made = await repositories.product.create({ brandId }, { name: name.trim() });
      router.push(`/products/${made.product!.id}`);
    } catch (err) {
      setError(err);
      setBusy(false);
    }
  }

  return (
    <div className="space-y-3">
      {products.length === 0 ? (
        <p className="text-sm text-muted">아직 제품이 없어요. 제품을 추가하면 자료와 사진을 넣을 수 있어요.</p>
      ) : (
        <ul className="divide-y divide-line rounded-xl border border-line">
          {products.map((p) => (
            <li key={p.id}>
              <Link href={`/products/${p.id}`} className="flex min-h-14 items-center gap-3 px-3 py-2.5 hover:bg-wash">
                {p.thumbnailUrl ? (
                  // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
                  <img src={p.thumbnailUrl} alt="" className="h-10 w-10 shrink-0 rounded-lg object-cover" />
                ) : (
                  <span className="h-10 w-10 shrink-0 rounded-lg bg-wash" />
                )}
                <span className="min-w-0 flex-1">
                  <span className="block truncate font-semibold">{p.name}</span>
                  <span className="block text-xs text-muted">
                    {p.price ? `${displayPrice(p.price)} · ` : ""}사진 {p.photoCount ?? 0}장 · 사실 {p.factCount ?? 0}개
                  </span>
                </span>
                {!p.factCount && <Chip tone="warn">사실을 넣어 주세요</Chip>}
                <span aria-hidden="true" className="text-muted">›</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
      {adding ? (
        <form onSubmit={create} className="flex flex-wrap gap-2">
          <Input required autoFocus maxLength={80} aria-label="제품 이름" placeholder="제품 이름 (예: 데일리 텀블러 480ml)" className="min-w-0 flex-1 basis-56"
            value={name} onChange={(e) => setName(e.target.value)} />
          <Button type="submit" variant="secondary" busy={busy} disabled={!name.trim()}>추가</Button>
          <Button type="button" variant="ghost" disabled={busy} onClick={() => setAdding(false)}>취소</Button>
        </form>
      ) : (
        <Button variant="secondary" size="sm" onClick={() => setAdding(true)}>+ 제품 추가</Button>
      )}
      <ErrorText error={error} />
    </div>
  );
}
