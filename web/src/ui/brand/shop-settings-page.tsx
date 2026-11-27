"use client";

import { useShop } from "@/application/shared/use-shop";
import { ErrorText, PageTitle, Spinner } from "@/ui/shared";
import { ShopSwitcher } from "@/ui/shared/shop-switcher";
import { ShopSettings } from "./shop-settings";

/** `/shop`: 지금 브랜드의 설정. 브랜드가 여러 개면 위에서 고른다 (고른 브랜드는 저장소·만들기에도 쓰인다). */
export default function ShopSettingsPage() {
  const { shops, shop, shopId, loading, error, choose, reload } = useShop();
  if (loading) return <Spinner />;
  if (error) return <ErrorText error={error} />;
  if (!shopId) return <ErrorText error="브랜드를 찾지 못했어요. 새로 고쳐 주세요" />;
  return (
    <>
      <PageTitle title="브랜드 설정" sub={shop?.name ? `${shop.name}의 말투·고지·로고를 정해요. 만드는 모든 글에 쓰여요` : undefined}
        action={<ShopSwitcher shops={shops} shopId={shopId} onChoose={choose} />} />
      <ShopSettings key={shopId} id={shopId} onSaved={() => void reload()} />
    </>
  );
}
