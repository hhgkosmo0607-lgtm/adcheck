"use client";

import { useRepositories } from "@/application/repositories";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { BrandOnboarding } from "@/ui/brand/brand-onboarding";
import { BrandProducts } from "@/ui/brand/brand-products";
import { Button, Card, ErrorText, PageTitle, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import { brandMark } from "@/domain/brand/brand-mark";

/** 예전 주소 `/brands`: 브랜드마다 제품을 한 화면에. 메뉴에서는 빠졌고, 브랜드를 하나 더 만드는 곳으로 남겨 둔다. */
export default function BrandsPage() {
  const repositories = useRepositories();
  const router = useRouter();
  const { data, error, loading } = useLoad(async () => {
    const brands = await repositories.brand.list();
    const products = await Promise.all(brands.map((b) => repositories.product.list({ brandId: b.id! })));
    return brands.map((brand, i) => ({ brand, products: products[i] }));
  });
  const [adding, setAdding] = useState(false);

  if (loading) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const rows = data ?? [];
  const created = (b: { id?: string }) => router.push(`/brands/${b.id}?welcome=1`);
  if (rows.length === 0) return <BrandOnboarding onCreated={created} />;

  return (
    <>
      <PageTitle title="브랜드·제품" sub="제품을 누르면 그 제품의 저장소가 열려요" />
      <div className="space-y-5">
        {rows.map(({ brand: b, products }) => (
          <Card key={b.id}>
            <div className="mb-4 flex flex-wrap items-center gap-3">
              <BrandMarkIcon brand={b} />
              <h2 className="min-w-0 flex-1 truncate text-lg font-bold">{b.name}</h2>
              <Link href={`/brands/${b.id}`} className="flex min-h-10 items-center rounded-lg px-2 text-sm font-semibold text-accent hover:text-accent-strong hover:underline">
                브랜드 설정
              </Link>
            </div>
            <BrandProducts brandId={b.id!} products={products} />
          </Card>
        ))}
        {adding ? (
          <div>
            <BrandOnboarding onCreated={created} />
            <Button variant="ghost" size="sm" className="mt-2" onClick={() => setAdding(false)}>취소</Button>
          </div>
        ) : (
          <Button variant="secondary" onClick={() => setAdding(true)}>+ 새 브랜드</Button>
        )}
      </div>
    </>
  );
}

/** 로고가 있으면 흰 바탕 네모 안에 로고, 없으면 대표 색 네모. */
function BrandMarkIcon({ brand }: { brand: { name?: string; logoUrl?: string | null; design?: { primaryColor?: string | null } | null } }) {
  const mark = brandMark(brand);
  if (mark.kind === "color") return <span className="h-8 w-8 shrink-0 rounded-lg" style={{ background: mark.color }} />;
  return (
    <span className="flex h-8 w-8 shrink-0 items-center justify-center overflow-hidden rounded-lg border border-line bg-white">
      {/* eslint-disable-next-line @next/next/no-img-element -- 서명된 주소 */}
      <img src={mark.url} alt={`${brand.name ?? "브랜드"} 로고`} className="max-h-full max-w-full object-contain p-0.5" />
    </span>
  );
}
