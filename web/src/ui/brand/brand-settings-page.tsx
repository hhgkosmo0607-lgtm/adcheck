"use client";

import { useRepositories } from "@/application/repositories";
import { DeleteButton, brandDeleteMessage } from "@/ui/shared/delete-button";
import Link from "next/link";
import { useParams, useSearchParams, useRouter } from "next/navigation";
import { BrandForm } from "@/ui/brand/brand-form";
import { InstagramPanel } from "@/ui/brand/instagram-panel";
import { LogoUploader } from "@/ui/brand/logo-uploader";
import { Card, ErrorText, LinkButton, PageTitle, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";

/** 브랜드 설정: 거의 안 바뀌는 것만. 사진·장점은 새 광고 화면(또는 제품 관리)에서 다룬다. */
export default function BrandSettingsPage() {
  const repositories = useRepositories();
  const router = useRouter();
  const { id } = useParams<{ id: string }>();
  const welcome = useSearchParams().get("welcome") === "1";
  const brand = useLoad(() => repositories.brand.get({ id }), [id]);
  const products = useLoad(() => repositories.product.list({ brandId: id }), [id]);

  if (brand.loading) return <Spinner />;
  if (brand.error) return <ErrorText error={brand.error} />;
  const { brand: b, logoUrl } = brand.data!;

  return (
    <>
      <PageTitle title="브랜드 관리" sub={b!.name} action={<LinkButton href={`/new?brand=${id}`}>광고 만들기</LinkButton>} />
      <div className="space-y-5">
        {welcome && (
          <Card className="border-ok/40 bg-ok/5">
            <h2 className="font-bold">브랜드가 만들어졌어요 🎉</h2>
            <p className="mt-1 text-sm text-muted">
              로고와 기본 정보는 채우면 광고에 반영돼요. 지금 안 채워도 광고를 만들 수 있고, 나중에 여기서 바꿀 수 있어요.
            </p>
            <div className="mt-3">
              <LinkButton href={`/new?brand=${id}`}>바로 광고 만들기</LinkButton>
            </div>
          </Card>
        )}
        <Card>
          <h2 className="mb-4 text-lg font-bold">로고</h2>
          <LogoUploader brandId={id} logoUrl={logoUrl} onChange={() => void brand.reload()} />
        </Card>
        <Card>
          <h2 className="mb-4 text-lg font-bold">기본 정보·금지 표현</h2>
          <BrandForm
            initial={b}
            submitLabel="저장"
            onSubmit={async (input) => {
              await repositories.brand.update({ id }, input);
              await brand.reload();
            }}
          />
        </Card>
        <Card>
          <h2 className="mb-4 text-lg font-bold">인스타그램</h2>
          <InstagramPanel brandId={id} />
        </Card>
        <Card>
          <h2 className="mb-1 text-lg font-bold">제품</h2>
          <p className="mb-4 text-sm text-muted">광고를 만들 때 추가한 제품이에요. 사진과 장점이 남아 있어 다음 광고에 다시 써요.</p>
          {products.loading ? (
            <Spinner small />
          ) : (products.data ?? []).length === 0 ? (
            <p className="text-sm text-muted">아직 없어요. 광고 제작에서 제품을 추가하면 여기에 보여요.</p>
          ) : (
            <ul className="divide-y divide-line rounded-xl border border-line">
              {products.data!.map((p) => (
                <li key={p.id}>
                  <Link href={`/products/${p.id}`} className="flex items-center gap-3 p-3 hover:bg-background">
                    {p.thumbnailUrl ? (
                      // eslint-disable-next-line @next/next/no-img-element -- 서명된 주소
                      <img src={p.thumbnailUrl} alt="" className="h-10 w-10 rounded-lg object-cover" />
                    ) : (
                      <span className="h-10 w-10 rounded-lg bg-line" />
                    )}
                    <span className="flex-1">
                      <span className="block font-medium">{p.name}</span>
                      <span className="block text-xs text-muted">
                        {p.price ? `${p.price} · ` : ""}사진 {p.photoCount} · 장점 {p.factCount}
                      </span>
                    </span>
                    <span className="text-sm text-muted">관리 →</span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </Card>
        <DeleteButton label="브랜드 삭제" message={brandDeleteMessage}
          onDelete={() => repositories.brand.remove({ id })}
          onDeleted={() => { router.replace("/brands"); router.refresh(); }} />
      </div>
    </>
  );
}
