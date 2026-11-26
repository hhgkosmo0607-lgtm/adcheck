"use client";

import { useSearchParams } from "next/navigation";
import { Suspense } from "react";
import { PageTitle, Spinner } from "@/ui/shared";
import { MakeSteps } from "@/ui/shared/make-steps";
import { ComposeStep } from "./compose-step";
import { ProductStep } from "./product-step";

/** `/make` 만들기: ① 제품 고르기 → ② 내용 구성(`?product=`) → ③ 결과물(`/make/result`). */
export default function MakePage() {
  return (
    <Suspense fallback={<Spinner />}>
      <Make />
    </Suspense>
  );
}

function Make() {
  const productId = useSearchParams().get("product");
  return (
    <>
      <PageTitle title="만들기" sub={productId ? "넣을 사실과 만들 결과물을 정해요. 고른 사실만 글에 들어가요" : "저장소의 제품 중에서 무엇으로 만들지 골라요"} />
      <MakeSteps current={productId ? 2 : 1} productId={productId} />
      {productId ? <ComposeStep key={productId} productId={productId} /> : <ProductStep />}
    </>
  );
}
