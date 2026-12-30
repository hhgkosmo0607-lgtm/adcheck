"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useBrandDocuments } from "@/application/product/use-documents";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { useShop } from "@/application/shared/use-shop";
import { brandDocDeleteMessage, brandDocDetail } from "@/domain/product/documents";
import { duplicateNames, readFacts, storeCounts } from "@/domain/product/facts";
import { displayPrice } from "@/domain/product/price";
import { Button, Card, Empty, ErrorText, Input, PageTitle, Spinner } from "@/ui/shared";
import { DocumentsPanel, type DocumentsTexts } from "./documents-panel";
import { ShopSwitcher } from "@/ui/shared/shop-switcher";

/** `/store` 내 저장소: 지금 브랜드의 제품 목록. 제품을 누르면 그 제품의 저장소(사실 목록·자료·사진·기본 정보)가 열린다. */
export default function StorePage() {
  const { shops, shopId, loading, error, choose } = useShop();
  return (
    <>
      <PageTitle title="내 저장소" sub="자료를 넣으면 제품별로 사실 목록이 만들어지고, 글은 확정한 사실로만 만들어요"
        action={<ShopSwitcher shops={shops} shopId={shopId} onChoose={choose} />} />
      {loading ? <Spinner /> : error ? <ErrorText error={error} /> : shopId ? <StoreProducts key={shopId} shopId={shopId} /> : null}
    </>
  );
}

function StoreProducts({ shopId }: { shopId: string }) {
  const repositories = useRepositories();
  const { data, error, loading, reload } = useLoad(async () => {
    const products = await repositories.product.list({ brandId: shopId });
    // 확정 대기 수는 제품 상세에만 있다. 못 읽은 제품은 목록의 수로 보인다 (저장소 전체를 막지 않는다)
    const facts = await Promise.all(products.map(p => repositories.product.get({ id: p.id! }).then(d => readFacts(d.facts), () => null)));
    return products.map((product, i) => ({ product, counts: storeCounts(product, facts[i]) }));
  }, [shopId]);

  const rows = data ?? [];

  return (
    <div className="space-y-5">
      <BrandInbox shopId={shopId} onProductsChanged={() => void reload()} />
      {loading && !data ? <Spinner /> : error ? <ErrorText error={error} /> : rows.length === 0 ? (
        <Empty>
          <p className="font-semibold text-ink">아직 제품이 없어요</p>
          <p className="mt-1">위에 자료를 한꺼번에 넣으면 제품이 자동으로 만들어져요. 제품을 직접 추가할 수도 있어요.</p>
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
                      {p.price && <span className="block truncate text-sm text-muted">{displayPrice(p.price)}</span>}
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
          <SameNames names={duplicateNames(rows.map(r => r.product.name ?? ""))} />
          <AddProduct shopId={shopId} />
        </>
      )}
    </div>
  );
}

const INBOX_TEXTS: DocumentsTexts = {
  drop: "제품 소개서, 카탈로그, 가격표 엑셀, 라벨 사진을 한꺼번에 끌어다 놓으세요",
  empty: "여러 제품이 섞인 자료도 괜찮아요. 읽으면서 사실을 제품별로 나누고, 없는 제품은 새로 만들어요. 사진과 스캔한 쪽은 AI가 글자를 읽어요. 나눈 사실은 제품마다 ‘확정 대기’로 들어가요.",
  detail: brandDocDetail,
  deleteMessage: brandDocDeleteMessage,
};

/** 자료 한꺼번에 넣기: 제품을 정하지 않고 브랜드에 올린다. 읽기가 끝나면 제품 목록(사실 수)을 다시 읽는다 */
function BrandInbox({ shopId, onProductsChanged }: { shopId: string; onProductsChanged: () => void }) {
  const docs = useBrandDocuments(shopId, onProductsChanged);
  return (
    <Card>
      <h2 className="text-lg font-bold">자료 한꺼번에 넣기</h2>
      <p className="mb-4 mt-1 text-sm text-muted">제품을 고르지 않아도 돼요. 사실을 제품별로 나눠 넣어요.</p>
      <DocumentsPanel docs={docs} texts={INBOX_TEXTS} />
    </Card>
  );
}

/** 이름이 같은 제품이 있으면, 한꺼번에 넣은 자료가 어느 제품에 들어가는지 알린다 */
function SameNames({ names }: { names: string[] }) {
  if (names.length === 0) return null;
  return (
    <p className="rounded-lg bg-wash px-3 py-2 text-sm text-muted" role="note">
      이름이 같은 제품이 있어요: {names.join(", ")}. 자료를 한꺼번에 넣으면 그 이름의 사실은 최근에 고친 제품에만 들어가요. 하나는 이름을 바꾸거나 지워 주세요.
    </p>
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
