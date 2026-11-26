"use client";

import { useCallback, useState } from "react";
import { currentShopId, defaultShopInput } from "@/domain/shop/shop";
import { useRepositories, type Repositories } from "../repositories";
import type { components } from "@/api/schema";
import { useLoad } from "./use-load";

type Shop = components["schemas"]["BrandListItem"];

// 같은 때에 두 번 불려도(개발 모드의 이중 실행, 한 화면의 두 조각) "내 가게"를 한 번만 만든다.
let ensuring: Promise<Shop[]> | null = null;

/** 가게 목록. 계정에 가게가 없으면 "내 가게"를 하나 만들어 돌려준다 (기존 브랜드 만들기 API) */
function ensureShops(repositories: Pick<Repositories, "brand">): Promise<Shop[]> {
  if (!ensuring) {
    ensuring = (async () => {
      const shops = await repositories.brand.list();
      if (shops.length > 0) return shops;
      return [await repositories.brand.create(defaultShopInput())];
    })().finally(() => { ensuring = null; });
  }
  return ensuring;
}

/**
 * 지금 가게. 화면에서는 브랜드를 "가게"라고 부르고, 저장소·만들기에 처음 오면 "내 가게"를 만들어 쓴다.
 * 가게가 여러 개면 마지막에 고른 가게(이 브라우저에 기억)를 쓴다.
 */
export function useShop() {
  const repositories = useRepositories();
  const { data: shops, error, loading, reload } = useLoad(() => ensureShops(repositories));
  const [chosen, setChosen] = useState<string | null>(null);
  const shopId = shops ? currentShopId(shops, chosen ?? repositories.browser.lastBrand()) : null;
  const choose = useCallback((id: string) => {
    repositories.browser.rememberBrand(id);
    setChosen(id);
  }, [repositories]);
  return { shops: shops ?? [], shop: shops?.find(s => s.id === shopId) ?? null, shopId, loading: loading && !shops, error, choose, reload };
}
