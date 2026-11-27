"use client";

import { useRouter } from "next/navigation";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { savesNotices } from "@/domain/shop/shop";
import { BrandForm } from "@/ui/brand/brand-form";
import { InstagramPanel } from "@/ui/brand/instagram-panel";
import { LogoUploader } from "@/ui/brand/logo-uploader";
import { Card, ErrorText, Spinner } from "@/ui/shared";
import { DeleteButton, brandDeleteMessage } from "@/ui/shared/delete-button";

/**
 * 브랜드 하나의 설정: 이름·타깃·말투·쓰지 않을 표현·필수 고지·대표 색, 로고, 인스타 연결, 브랜드 삭제.
 * `/shop`(지금 브랜드)과 예전 주소 `/brands/{id}`가 같이 쓴다.
 */
export function ShopSettings({ id, onSaved }: { id: string; onSaved?: () => void }) {
  const repositories = useRepositories();
  const router = useRouter();
  const brand = useLoad(() => repositories.brand.get({ id }), [id]);

  if (brand.loading && !brand.data) return <Spinner />;
  if (brand.error) return <ErrorText error={brand.error} />;
  const { brand: b, logoUrl } = brand.data!;

  return (
    <div className="max-w-3xl space-y-5">
      <Card>
        <h2 className="mb-5 text-lg font-bold">기본 정보</h2>
        <BrandForm
          key={b?.id}
          initial={b}
          submitLabel="저장"
          onSubmit={async (input) => {
            const saved = await repositories.brand.update({ id }, input);
            await brand.reload();
            onSaved?.();
            return savesNotices(saved);
          }}
        />
      </Card>
      <Card>
        <h2 className="mb-4 text-lg font-bold">로고</h2>
        <LogoUploader brandId={id} logoUrl={logoUrl} onChange={() => void brand.reload()} />
      </Card>
      <Card>
        <h2 className="mb-4 text-lg font-bold">인스타그램 연결</h2>
        <InstagramPanel brandId={id} />
      </Card>
      <DeleteButton label="브랜드 삭제" message={brandDeleteMessage}
        onDelete={() => repositories.brand.remove({ id })}
        onDeleted={() => { router.replace("/store"); router.refresh(); }} />
    </div>
  );
}
