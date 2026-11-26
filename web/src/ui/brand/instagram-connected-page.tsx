"use client";

import { useSearchParams } from "next/navigation";
import { Suspense } from "react";
import { Card, LinkButton, Spinner } from "@/ui/shared";

/** 인스타 연결이 끝나면 백엔드 콜백이 이 화면으로 돌려보낸다. */
export default function InstagramConnectedPage() {
  return (
    <Suspense fallback={<Spinner />}>
      <Result />
    </Suspense>
  );
}

function Result() {
  const params = useSearchParams();
  const result = params.get("result");
  const brandId = params.get("brandId");
  return (
    <Card className="mx-auto max-w-md text-center">
      {result === "ok" ? (
        <>
          <p className="text-lg font-bold">인스타 계정을 연결했어요</p>
          <p className="mt-1 text-sm text-muted">계정 성격(브랜드 공식 / 홍보·협찬)을 확인해주세요.</p>
        </>
      ) : result === "cancelled" ? (
        <p className="text-lg font-bold">연결을 취소했어요</p>
      ) : (
        <>
          <p className="text-lg font-bold">연결하지 못했어요</p>
          <p className="mt-2 text-sm text-muted">{params.get("message") ?? "다시 시도해주세요."}</p>
        </>
      )}
      <LinkButton href={brandId ? `/brands/${brandId}` : "/brands"} className="mt-5">
        브랜드 화면으로
      </LinkButton>
    </Card>
  );
}
