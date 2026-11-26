"use client";

import { useParams, useSearchParams } from "next/navigation";
import { Card, LinkButton, PageTitle } from "@/ui/shared";
import { ShopSettings } from "./shop-settings";

/** 예전 주소 `/brands/{id}`: 그 가게의 설정. 메뉴의 "가게 설정"(`/shop`)과 같은 내용을 가게를 정해서 연다. */
export default function BrandSettingsPage() {
  const { id } = useParams<{ id: string }>();
  const welcome = useSearchParams().get("welcome") === "1";
  return (
    <>
      <PageTitle title="가게 설정" action={<LinkButton variant="secondary" href="/store">내 저장소로</LinkButton>} />
      {welcome && (
        <Card className="mb-5 max-w-3xl border-accent/30 bg-tint">
          <h2 className="font-bold">가게를 만들었어요</h2>
          <p className="mt-1 text-sm text-muted">다음은 제품이에요. 저장소에 제품을 추가하고 자료를 넣으면 글을 만들 수 있어요. 로고와 말투는 나중에 채워도 돼요.</p>
          <LinkButton href="/store" className="mt-3">저장소에 제품 추가하기</LinkButton>
        </Card>
      )}
      <ShopSettings key={id} id={id} />
    </>
  );
}
