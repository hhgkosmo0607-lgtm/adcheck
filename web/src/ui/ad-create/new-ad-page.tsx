"use client";

import { useRepositories } from "@/application/repositories";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { readFactCodes } from "@/domain/make/make";
import { Suspense, useState } from "react";
import { collapse, COLLAPSED_BRANDS } from "@/domain/shared/collapse";
import { BrandOnboarding } from "@/ui/brand/brand-onboarding";
import { QuickAd } from "@/ui/ad-create/quick-ad";
import { cx, ErrorText, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";

/** 광고 제작은 한 화면으로 모은다. 예시에서 구성과 글 배치를 함께 고른다. */
export default function NewAdPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <NewAd />
    </Suspense>
  );
}

function NewAd() {
  const repositories = useRepositories();
  const router = useRouter();
  const brands = useLoad(() => repositories.brand.list());
  const params = useSearchParams();
  const product = params.get("product");
  // 만들기에서 넘어왔으면 거기서 고른 사실만 쓴다
  const factCodes = readFactCodes(params.get("facts"));
  // 제품을 정해서 왔으면(제품 화면의 "이 제품으로 광고 만들기") 그 제품의 브랜드로 연다
  const productBrand = useLoad(
    () =>
      product
        ? repositories.product.get({ id: product }).then((d) => d.product?.brandId ?? null)
        : Promise.resolve(null),
    [product],
  );
  if (brands.loading || productBrand.loading) return <Spinner />;
  if (brands.error) return <ErrorText error={brands.error} />;
  const list = brands.data ?? [];
  if (list.length === 0) return <BrandOnboarding onCreated={(b) => router.push(`/brands/${b.id}?welcome=1`)} />;
  // 브랜드: 제품의 브랜드 → 주소의 brand → 이 브라우저에서 마지막으로 쓴 브랜드 → 첫 브랜드
  const known = (id: string | null | undefined) => (id && list.some((b) => b.id === id) ? id : null);
  // (제품을 뺀 직후에는 이전 제품의 브랜드가 잠깐 남아 있으므로 주소에 제품이 있을 때만 본다)
  const brandId =
    known(product ? productBrand.data : null) ?? known(params.get("brand")) ?? known(repositories.browser.lastBrand()) ?? list[0].id!;
  const brand = list.find((b) => b.id === brandId)!;
  const link = (nextBrand: string) => `/new?brand=${nextBrand}`;
  // 브랜드가 여러 개일 때만: 줄바꿈 칩. 최근 광고를 만든 브랜드가 앞(서버 순서), 많으면 앞 몇 개만 보이고 펼치기
  const brandPicker = list.length > 1 ? (
    <BrandChips list={list} brandId={brandId} onPick={(id) => {
      if (id === brandId) return;
      repositories.browser.rememberBrand(id);
      // 다른 브랜드의 제품은 이어서 쓰지 않는다
      router.replace(link(id));
    }} />
  ) : null;
  return (
    <div className="max-w-2xl lg:max-w-none">
      <p className="mb-5 text-sm text-muted">
        여기서는 인스타 광고를 만들어요. 블로그 글과 상세페이지는{" "}
        <Link href={product ? `/make?product=${product}` : "/make"} className="font-semibold text-accent underline-offset-2 hover:underline">만들기</Link>에서 만들 수 있어요.
      </p>
      {/* 예전 mode 주소도 같은 화면으로 연다. 브랜드·제품이 바뀌면 입력 상태를 새로 만든다. */}
      <QuickAd key={`${brandId}-${product ?? "new"}`} brandId={brandId} brand={brand} initialProductId={product} initialFactCodes={factCodes} brandPicker={brandPicker} />
    </div>
  );
}

function BrandChips({ list, brandId, onPick }: { list: { id?: string; name?: string }[]; brandId: string; onPick: (id: string) => void }) {
  const [open, setOpen] = useState(false);
  const { shown, hidden } = collapse(list, COLLAPSED_BRANDS, open, (b) => b.id === brandId);
  return (
    <div className="mb-3 flex flex-wrap items-center gap-1.5 text-sm" role="group" aria-label="브랜드">
      <span className="pr-1 text-muted">브랜드</span>
      {shown.map((b) => (
        <button
          key={b.id}
          type="button"
          aria-pressed={b.id === brandId}
          onClick={() => onPick(b.id!)}
          className={cx("rounded-full border px-3 py-1", b.id === brandId ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface")}
        >
          {b.name}
        </button>
      ))}
      {(hidden > 0 || open) && list.length > COLLAPSED_BRANDS && (
        <button type="button" aria-expanded={open} onClick={() => setOpen(!open)} className="rounded-full px-2 py-1 text-accent hover:underline">
          {open ? "접기" : `펼치기 +${hidden}`}
        </button>
      )}
    </div>
  );
}
