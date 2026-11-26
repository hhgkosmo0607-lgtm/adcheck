"use client";

import { useRepositories } from "@/application/repositories";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { BrandOnboarding } from "@/ui/brand/brand-onboarding";
import { ErrorText, PageTitle, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import { brandMark } from "@/domain/brand/brand-mark";

/** 브랜드 목록과 새 브랜드 추가. 브랜드를 고르면 그 브랜드 관리 화면으로 간다. */
export default function BrandsPage() {
  const repositories = useRepositories();
  const router = useRouter();
  const { data, error, loading } = useLoad(() => repositories.brand.list());
  const [adding, setAdding] = useState(false);

  if (loading) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  const brands = data ?? [];
  const created = (b: { id?: string }) => router.push(`/brands/${b.id}?welcome=1`);
  if (brands.length === 0) return <BrandOnboarding onCreated={created} />;

  return (
    <>
      <PageTitle title="브랜드 관리" sub="브랜드마다 말투·색·로고·인스타 계정을 따로 둘 수 있어요" />
      <div className="grid gap-3 sm:grid-cols-2">
        {brands.map((b) => (
          <Link key={b.id} href={`/brands/${b.id}`} className="flex items-center gap-3 rounded-2xl border border-line bg-surface p-5 hover:border-ink">
            <BrandMarkIcon brand={b} />
            <span className="font-bold">{b.name}</span>
          </Link>
        ))}
        {!adding && (
          <button
            type="button"
            onClick={() => setAdding(true)}
            className="flex items-center gap-3 rounded-2xl border border-dashed border-line p-5 text-left text-muted hover:border-ink hover:text-ink"
          >
            <span className="flex h-8 w-8 items-center justify-center rounded-lg border border-dashed border-current text-lg">+</span>
            <span className="font-bold">새 브랜드</span>
          </button>
        )}
      </div>
      {adding && (
        <div className="mt-6">
          <BrandOnboarding onCreated={created} />
          <button type="button" onClick={() => setAdding(false)} className="mx-auto mt-3 block text-sm text-muted hover:text-ink">
            취소
          </button>
        </div>
      )}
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
