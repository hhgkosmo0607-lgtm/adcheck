"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { useShop } from "@/application/shared/use-shop";
import { readFacts, storeCounts } from "@/domain/product/facts";
import { Button, Empty, ErrorText, Input, PageTitle, Spinner } from "@/ui/shared";
import { ShopSwitcher } from "@/ui/shared/shop-switcher";

/** `/store` 내 저장소: 지금 브랜드의 제품 목록. 제품을 누르면 그 제품의 저장소(사실 목록·자료·사진·기본 정보)가 열린다. */
export default function StorePage() {
  const { shops, shopId, loading, error, choose } = useShop();
  return (
    <>
      <PageTitle title="내 저장소" sub="제품마다 자료를 넣어 두면 사실 목록이 만들어지고, 글은 그 사실로만 만들어요"
        action={<ShopSwitcher shops={shops} shopId={shopId} onChoose={choose} />} />
      {loading ? <Spinner /> : error ? <ErrorText error={error} /> : shopId ? <StoreProducts key={shopId} shopId={shopId} /> : null}
    </>
  );
}

function StoreProducts({ shopId }: { shopId: string }) {
  const repositories = useRepositories();
  const { data, error, loading } = useLoad(async () => {
    const products = await repositories.product.list({ brandId: shopId });
    // 확정 대기 수는 제품 상세에만 있다. 못 읽은 제품은 목록의 수로 보인다 (저장소 전체를 막지 않는다)
    const facts = await Promise.all(products.map(p => repositories.product.get({ id: p.id! }).then(d => readFacts(d.facts), () => null)));
    return products.map((product, i) => ({ product, counts: storeCounts(product, facts[i]) }));
  }, [shopId]);

  if (loading && !data) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const rows = data ?? [];

  return (
    <div className="space-y-5">
      {rows.length === 0 ? (
        <Empty>
          <p className="font-semibold text-ink">아직 제품이 없어요</p>
          <p className="mt-1">제품을 추가하고 문서나 판매 링크를 넣으면 사실 목록이 만들어져요.</p>
          <div className="mx-auto mt-5 max-w-md text-left"><AddProduct shopId={shopId} open /></div>
        </Empty>
      ) : (
        <>
          <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {rows.map(({ product: p, counts }) => (
              <li key={p.id}>
                <Link href={`/products/${p.id}`} className="flex h-full flex-col gap-4 rounded-2xl border border-line bg-surface p-4 hover:border-accent">
                  <span className="flex items-center gap-3">
                    {p.thumbnailUrl ? (
                      // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
                      <img src={p.thumbnailUrl} alt="" className="h-12 w-12 shrink-0 rounded-lg object-cover" />
                    ) : (
                      <span className="h-12 w-12 shrink-0 rounded-lg bg-wash" />
                    )}
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-[17px] font-bold">{p.name}</span>
                      {p.price && <span className="block truncate text-sm text-muted">{p.price}</span>}
                    </span>
                  </span>
                  <dl className="mt-auto grid grid-cols-3 gap-2 border-t border-line pt-3 text-center">
                    <Count label="확정 사실" value={counts.confirmed} />
                    <Count label="확정 대기" value={counts.pending} warn={counts.pending > 0} />
                    <Count label="사진" value={counts.photos} />
                  </dl>
                </Link>
              </li>
            ))}
          </ul>
          <AddProduct shopId={shopId} />
        </>
      )}
    </div>
  );
}

function Count({ label, value, warn }: { label: string; value: number; warn?: boolean }) {
  return (
    <div>
      <dt className="text-xs text-muted">{label}</dt>
      <dd className={warn ? "text-lg font-bold text-warn" : "text-lg font-bold"}>{value}</dd>
    </div>
  );
}

/** 제품 추가: 이름만 받고 바로 그 제품의 저장소(자료 탭)로 간다 */
function AddProduct({ shopId, open = false }: { shopId: string; open?: boolean }) {
  const repositories = useRepositories();
  const router = useRouter();
  const [adding, setAdding] = useState(open);
  const [name, setName] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  async function create(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const made = await repositories.product.create({ brandId: shopId }, { name: name.trim() });
      router.push(`/products/${made.product!.id}?tab=sources`);
    } catch (err) {
      setError(err);
      setBusy(false);
    }
  }

  if (!adding) return <Button variant="secondary" onClick={() => setAdding(true)}>+ 제품 추가</Button>;
  return (
    <div className="space-y-2">
      <form onSubmit={create} className="flex flex-wrap gap-2">
        <Input required autoFocus={!open} maxLength={80} aria-label="제품 이름" placeholder="제품 이름 (예: 데일리 텀블러 480ml)" className="min-w-0 flex-1 basis-56"
          value={name} onChange={(e) => setName(e.target.value)} />
        <Button type="submit" busy={busy} disabled={!name.trim()}>제품 추가</Button>
        {!open && <Button type="button" variant="ghost" disabled={busy} onClick={() => setAdding(false)}>취소</Button>}
      </form>
      <ErrorText error={error} />
    </div>
  );
}
