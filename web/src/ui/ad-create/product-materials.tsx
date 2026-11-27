"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { FactsPicker } from "@/ui/product/facts-picker";
import { PhotoPicker } from "@/ui/product/photo-picker";
import { SpecsEditor } from "@/ui/product/specs-editor";
import { suggestionSource, withConfirmedFacts, type FactSourceInput } from "@/domain/product/facts";
import { specLinesOf } from "@/domain/product/specs";
import { Button, ErrorText, Spinner } from "@/ui/shared";
import { useLoad } from "@/application/shared/use-load";
import type { Genre, ProductDetail, Template } from "@/application/shared/types";

/** warning: 판매 페이지에만 근거가 있는 최상급·효능 표현 경고 (서버가 붙임) */
type Suggestion = { content: string; evidence: string; warning?: string; source?: FactSourceInput };

/** 탭을 가려도 입력을 보존한다. 특징·근거와 사진은 각 제품에 저장한다. */
export function ProductMaterials({ id, genre, template, layout, onChange, onKey }: {
  id: string; genre: Genre | null; template: Template; layout: "AUTO" | "OVERLAY" | "SEPARATE";
  onChange: (id: string, detail: ProductDetail) => void;
  onKey: (id: string, code: string) => void;
}) {
  const repositories = useRepositories();
  const detail = useLoad(async () => {
    const d = withConfirmedFacts(await repositories.product.get({ id }));
    onChange(id, d); return d;
  }, [id]);
  const [suggestions, setSuggestions] = useState<Suggestion[]>([]);
  const [picked, setPicked] = useState<Set<number>>(new Set());
  const [key, setKey] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  async function find() {
    setBusy(true); setError(null);
    try {
      const result = await repositories.product.suggestFacts({ id });
      setSuggestions((result.suggestions ?? []).filter(s => s.content && s.evidence).map(s => ({ content: s.content!, evidence: s.evidence!, warning: s.warning ?? undefined, source: suggestionSource(s) }))); setPicked(new Set());
    } catch (e) { setError(e); } finally { setBusy(false); }
  }
  async function save() {
    setBusy(true); setError(null);
    try {
      for (const [i, s] of suggestions.entries()) if (picked.has(i)) {
        await repositories.product.addFact({ id }, { content: s.content, evidence: s.evidence, source: s.source });
        // 하나씩 저장 표시를 지워 재시도해도 같은 특징이 두 번 저장되지 않게 한다.
        setPicked(prev => { const next = new Set(prev); next.delete(i); return next; });
      }
      setSuggestions([]); await detail.reload();
    } catch (e) { setError(e); } finally { setBusy(false); }
  }
  if (detail.loading && !detail.data) return <Spinner small />;
  if (detail.error) return <ErrorText error={detail.error} />;
  const d = detail.data;
  if (!d) return null;
  return <div className="space-y-6">
    <div id={`mixed-${id}-SCENE`} tabIndex={-1}><h3 className="mb-2 font-bold">{d.product?.name} 사진</h3>
      <PhotoPicker productId={id} photos={d.photos ?? []} onChange={() => void detail.reload()} hasLink={!!d.product?.salesUrl}
        limit={d.photoLimit} genre={genre} template={template} textLayout={layout} guideInitiallyOpen />
    </div>
    <div id={`mixed-${id}-BENEFIT`} tabIndex={-1} className="space-y-3"><h3 className="font-bold">특징 확인</h3>
      <p className="text-sm text-muted">이 제품의 특징과 근거를 적어주세요. 다른 제품의 정보와 섞지 않아요.</p>
      <div className="flex justify-start"><Button variant="secondary" busy={busy} disabled={!d.product?.salesUrl && !d.photos?.length} onClick={find}>AI로 특징 찾기</Button></div>
      {suggestions.length > 0 && <div className="space-y-2">
        {/* 후보가 여러 개면 하나씩 누르지 않고 한 번에 고르거나 풀 수 있게 */}
        <div className="flex items-center gap-3 text-sm">
          <button type="button" className="font-semibold text-accent"
            onClick={() => setPicked(picked.size === suggestions.length ? new Set() : new Set(suggestions.map((_, i) => i)))}>
            {picked.size === suggestions.length ? "전체 해제" : "전체 선택"}
          </button>
          <span className="text-muted">찾은 특징 {suggestions.length}개</span>
        </div>
        {suggestions.map((s, i) => <label key={i} className="flex gap-2 rounded-xl border border-line p-3 text-sm">
          <input type="checkbox" checked={picked.has(i)} onChange={() => setPicked(prev => { const next = new Set(prev); if (next.has(i)) next.delete(i); else next.add(i); return next; })} />
          <span>{s.content}<span className="block text-xs text-muted">{s.evidence}</span>
            {s.warning && <span className="mt-1 block text-xs text-warn">⚠ {s.warning}</span>}</span>
        </label>)}
        <Button busy={busy} disabled={!picked.size} onClick={save}>고른 특징 {picked.size}개 저장</Button>
      </div>}
      <FactsPicker genre={d.product?.genre as Genre | undefined} productId={id} facts={d.facts ?? []} selectedCode={key} itemLabel="특징" onSelect={code => { setKey(code); onKey(id, code); }} onChange={() => void detail.reload()} />
      <ErrorText error={error} />
    </div>
    <div id={`mixed-${id}-SPEC`} tabIndex={-1} className="space-y-2"><h3 className="font-bold">상세 정보 <span className="text-sm font-normal text-muted">(선택)</span></h3>
      <p className="text-sm text-muted">용량·무게·크기·소재·구성품·관리법처럼 적어 주세요. 혼합형에는 적은 그대로 상세 카드의 표로 들어가요.</p>
      <SpecsEditor key={id} productId={id} salesUrl={d.product?.salesUrl} lines={specLinesOf(d.product?.specs?.lines)} onChange={() => void detail.reload()} />
    </div>
  </div>;
}
