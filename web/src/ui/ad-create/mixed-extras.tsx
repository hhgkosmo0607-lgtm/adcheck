"use client";

import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { chooseCreative, type EvidenceProduct } from "@/domain/ad-create/creative-choice";
import type { AdExtras } from "@/domain/ad-create/mixed-flow";
import { CreativeEvidenceFields } from "./creative-evidence";
import { ErrorText } from "@/ui/shared";

/** 기존 자료 입력을 혼합형의 독립적인 후기·혜택 입력으로 재사용한다. */
export function MixedExtras({ value, onChange, products, salesUrl }: {
  value: AdExtras; onChange: (value: AdExtras) => void; products: EvidenceProduct[]; salesUrl?: string;
}) {
  const { product } = useRepositories();
  const [candidates, setCandidates] = useState<{ quote: string; sourceUrl: string }[] | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  async function findReviews() {
    if (!products[0] || busy) return;
    setBusy(true); setError(null); setCandidates(null);
    try { setCandidates(await product.suggestReviews({ id: products[0].id })); }
    catch (e) { setError(e); }
    finally { setBusy(false); }
  }
  return <section className="space-y-4 rounded-2xl border border-line p-4">
    <h2 className="font-bold">더 넣을 카드 (선택)</h2>
    <p className="text-sm text-muted">상세 정보 카드는 위 제품 칸의 &lsquo;상세 정보&rsquo;에 적으면 들어가요.</p>
    <div className="space-y-3">
      <h3 className="font-semibold">후기</h3>
      {salesUrl && <button type="button" disabled={busy} onClick={() => void findReviews()} className="rounded-lg border border-line px-3 py-2 text-sm disabled:opacity-40">{busy ? "후기 찾는 중…" : "판매 페이지에서 후기 찾기"}</button>}
      <ErrorText error={error} />
      {candidates?.length === 0 && <p role="status" className="text-sm text-muted">후기를 찾지 못했어요. 직접 넣은 후기가 없으면 후기 카드는 빠져요. 후기를 늦게 불러오는 판매 사이트는 찾지 못할 수 있어요.</p>}
      {candidates?.map((candidate, i) => <button key={i} type="button" className="block w-full rounded-lg border border-line p-3 text-left text-sm"
        onClick={() => onChange({ ...value, review: { ...candidate, productId: products[0].id, approved: false } })}>
        <span className="block">{candidate.quote}</span><span className="block break-all text-xs text-muted">{candidate.sourceUrl}</span><span>이 후기 고르기 · 아래에서 광고 사용 확인</span>
      </button>)}
    </div>
    {([['review', 'REVIEW', '후기'], ['offer', 'OFFER', '혜택']] as const).map(([key, direction, label]) => <div key={key} id={`mixed-${products[0]?.id}-${direction === "REVIEW" ? "QUOTE" : "TERMS"}`} tabIndex={-1} className="space-y-2">
      <label className="flex gap-2 text-sm"><input type="checkbox" checked={!!value[key]} onChange={e => onChange({ ...value, [key]: e.target.checked ? key === "review"
        ? { productId: products[0]?.id ?? "", quote: "", sourceUrl: "", approved: false }
        : { productId: products[0]?.id ?? "", startsOn: "", endsOn: "", conditions: "", sourceUrl: "", salesUrl: "", confirmed: false } : undefined })} />{label} 카드 넣기</label>
      {value[key] && <CreativeEvidenceFields value={{ ...chooseCreative(direction), evidence: { [key]: value[key] } }} products={products}
        onChange={choice => onChange({ ...value, [key]: choice.evidence?.[key] })} />}
    </div>)}
  </section>;
}
