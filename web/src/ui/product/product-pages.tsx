"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { useLoad } from "@/application/shared/use-load";
import { createBody, createLabel, formatWhen, kindLabel, PAGE_KINDS, statusLabel, statusTone, summaryCheck } from "@/domain/page/page";
import type { PageKind } from "@/domain/page/types";
import { Button, Chip, ErrorText, Field, Input, Spinner, Textarea } from "@/ui/shared";

/** 제품 화면의 블로그 글·상세페이지: 만들기 단추, 간단한 선택, 만든 결과 목록. */
export function ProductPages({ productId }: { productId: string }) {
  const repositories = useRepositories();
  const router = useRouter();
  const { data: pages, error: listError, loading } = useLoad(() => repositories.page.list({ productId }), [productId]);
  const [kind, setKind] = useState<PageKind | null>(null);
  const [includePrice, setIncludePrice] = useState(true);
  const [mustInclude, setMustInclude] = useState("");
  const [tone, setTone] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  async function create(e: React.FormEvent) {
    e.preventDefault();
    if (!kind) return;
    setBusy(true);
    setError(null);
    try {
      const made = await repositories.page.create({ productId }, createBody(kind, { includePrice, mustInclude, tone }));
      router.push(`/pages/${made.id}`);
    } catch (err) {
      setError(err);
      setBusy(false);
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap gap-2">
        {PAGE_KINDS.map(k => (
          <Button key={k} type="button" variant={kind === k ? "primary" : "secondary"} disabled={busy} onClick={() => setKind(kind === k ? null : k)}>
            {createLabel(k)}
          </Button>
        ))}
      </div>
      {kind && (
        <form onSubmit={create} className="space-y-4 rounded-xl border border-line p-4">
          <label className="flex items-center gap-2 text-[15px]">
            <input type="checkbox" checked={includePrice} onChange={e => setIncludePrice(e.target.checked)} />
            가격 넣기
          </label>
          <Field label="꼭 넣을 내용 (선택)" hint="사실 목록에 있는 내용이어야 글에 들어가요">
            <Textarea maxLength={500} className="min-h-20" placeholder="예: 3월 말까지 무료 배송" value={mustInclude} onChange={e => setMustInclude(e.target.value)} />
          </Field>
          <Field label="말투 메모 (선택)">
            <Input maxLength={200} placeholder="예: 친구에게 말하듯 편하게" value={tone} onChange={e => setTone(e.target.value)} />
          </Field>
          <ErrorText error={error} />
          <div className="flex gap-2">
            <Button type="submit" busy={busy}>{createLabel(kind)}</Button>
            <Button type="button" variant="ghost" disabled={busy} onClick={() => setKind(null)}>취소</Button>
          </div>
        </form>
      )}
      {loading && !pages && <Spinner />}
      {listError != null && <ErrorText error={listError} />}
      {pages && pages.length === 0 && <p className="text-sm text-muted">아직 만든 글이 없어요.</p>}
      {pages && pages.length > 0 && (
        <ul className="divide-y divide-line rounded-xl border border-line">
          {pages.map(p => {
            const check = summaryCheck(p);
            return (
              <li key={p.id}>
                <Link href={`/pages/${p.id}`} className="flex flex-wrap items-center gap-2 px-4 py-3 hover:bg-background">
                  <Chip>{kindLabel(p.kind)}</Chip>
                  <span className="min-w-0 flex-1 truncate text-[15px] font-semibold">{p.title || "제목 없음"}</span>
                  <Chip tone={statusTone(p.status)}>{statusLabel(p.status)}</Chip>
                  {check && <Chip tone={check.tone}>{check.label}</Chip>}
                  <span className="text-xs text-muted">{formatWhen(p.createdAt)}</span>
                </Link>
              </li>
            );
          })}
        </ul>
      )}
    </div>
  );
}
