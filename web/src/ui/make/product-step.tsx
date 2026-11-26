"use client";

import Link from "next/link";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { useShop } from "@/application/shared/use-shop";
import { makeHref } from "@/domain/make/make";
import { readFacts, storeCounts } from "@/domain/product/facts";
import { Empty, ErrorText, LinkButton, Spinner } from "@/ui/shared";
import { ShopSwitcher } from "@/ui/shared/shop-switcher";

/** 1단계: 제품 고르기. 확정 사실이 없는 제품은 고를 수 없고 저장소로 보낸다. */
export function ProductStep() {
  const { shops, shopId, loading, error, choose } = useShop();
  if (loading) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  if (!shopId) return null;
  return (
    <div className="space-y-4">
      <ShopSwitcher shops={shops} shopId={shopId} onChoose={choose} />
      <Products key={shopId} shopId={shopId} />
    </div>
  );
}

function Products({ shopId }: { shopId: string }) {
  const repositories = useRepositories();
  const { data, error, loading } = useLoad(async () => {
    const products = await repositories.product.list({ brandId: shopId });
    const facts = await Promise.all(products.map(p => repositories.product.get({ id: p.id! }).then(d => readFacts(d.facts), () => null)));
    return products.map((product, i) => ({ product, counts: storeCounts(product, facts[i]) }));
  }, [shopId]);

  if (loading && !data) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const rows = data ?? [];
  if (rows.length === 0) {
    return (
      <Empty>
        <p className="font-semibold text-ink">저장소에 제품이 없어요</p>
        <p className="mt-1">제품을 추가하고 사실을 넣으면 여기서 고를 수 있어요.</p>
        <LinkButton href="/store" className="mt-5">저장소에 제품 추가하기</LinkButton>
      </Empty>
    );
  }

  return (
    <ul className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
      {rows.map(({ product: p, counts }) => {
        const ready = counts.confirmed > 0;
        const inner = (
          <>
            {p.thumbnailUrl ? (
              // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
              <img src={p.thumbnailUrl} alt="" className="h-12 w-12 shrink-0 rounded-lg object-cover" />
            ) : (
              <span className="h-12 w-12 shrink-0 rounded-lg bg-wash" />
            )}
            <span className="min-w-0 flex-1">
              <span className="block truncate text-[17px] font-bold">{p.name}</span>
              <span className="block text-sm text-muted">
                확정 사실 {counts.confirmed}개{counts.pending > 0 ? ` · 확정 대기 ${counts.pending}개` : ""}
              </span>
            </span>
          </>
        );
        return (
          <li key={p.id}>
            {ready ? (
              <Link href={makeHref(p.id)} className="flex h-full min-h-20 items-center gap-3 rounded-2xl border border-line bg-surface p-4 hover:border-accent">
                {inner}
                <span aria-hidden="true" className="text-xl text-muted">›</span>
              </Link>
            ) : (
              <div className="flex h-full flex-col gap-3 rounded-2xl border border-dashed border-line p-4">
                <div className="flex items-center gap-3">{inner}</div>
                <p className="text-sm text-warn">저장소에서 사실을 먼저 넣어 주세요</p>
                <LinkButton href={`/products/${p.id}?tab=facts`} variant="secondary" size="sm" className="self-start">저장소로 가기</LinkButton>
              </div>
            )}
          </li>
        );
      })}
    </ul>
  );
}
