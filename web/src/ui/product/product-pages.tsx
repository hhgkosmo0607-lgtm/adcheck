"use client";

import Link from "next/link";
import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { formatWhen, kindLabel, statusLabel, statusTone, summaryCheck } from "@/domain/page/page";
import { makeHref } from "@/domain/make/make";
import { Button, Chip, ErrorText, LinkButton, Spinner } from "@/ui/shared";

/** 목록이 길면 앞의 몇 개만 보이고 나머지는 펼친다 */
const SHOWN = 8;

/** 제품 저장소의 "만든 글": 이 제품으로 만든 블로그 글·상세페이지 목록 (제목·종류·만든 때·검수 → `/pages/{id}`). */
export function ProductPages({ productId }: { productId: string }) {
  const repositories = useRepositories();
  const { data: pages, error, loading } = useLoad(() => repositories.page.list({ productId }), [productId]);
  const [all, setAll] = useState(false);

  if (loading && !pages) return <Spinner small />;
  if (error != null) return <ErrorText error={error} />;
  if (!pages || pages.length === 0) {
    return (
      <div className="rounded-xl border border-dashed border-line px-4 py-8 text-center">
        <p className="text-sm text-muted">아직 이 제품으로 만든 글이 없어요.</p>
        <LinkButton href={makeHref(productId)} variant="secondary" className="mt-3">이 제품으로 만들기</LinkButton>
      </div>
    );
  }
  return (
    <>
      <ul className="divide-y divide-line rounded-xl border border-line">
        {(all ? pages : pages.slice(0, SHOWN)).map(p => {
          const check = summaryCheck(p);
          return (
            <li key={p.id}>
              <Link href={`/pages/${p.id}`} className="flex min-h-14 flex-wrap items-center gap-x-3 gap-y-1 px-4 py-2.5 hover:bg-wash">
                <span className="min-w-0 flex-1 basis-48">
                  <span className="block truncate text-[15px] font-semibold">{p.title || "제목 없음"}</span>
                  <span className="block text-xs text-muted">{kindLabel(p.kind)} · {formatWhen(p.createdAt)}</span>
                </span>
                {check ? <Chip tone={check.tone}>{check.label}</Chip> : <Chip tone={statusTone(p.status)}>{statusLabel(p.status)}</Chip>}
              </Link>
            </li>
          );
        })}
      </ul>
      {pages.length > SHOWN && (
        <Button variant="ghost" size="sm" className="mt-1" aria-expanded={all} onClick={() => setAll(!all)}>
          {all ? "접기" : `${pages.length - SHOWN}개 더 보기`}
        </Button>
      )}
    </>
  );
}
