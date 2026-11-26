"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { Button, ErrorText, Input } from "@/ui/shared";
import { addSpecLine, cleanSpecs, pickError, recommendedIndexes, removeSpecLine, sameSpecs, SPEC_LIMITS, specCandidatesOf, specsError, updateSpecLine, type SpecCandidate, type SpecLine } from "@/domain/product/specs";

/**
 * 상세 정보 (선택): 용량·무게·크기·소재·구성품·관리법 같은 항목·내용 줄. 제품에 저장해 다음 광고에도 쓴다.
 * 혼합형에서는 적은 그대로 상세 카드의 표가 된다 (AI가 바꾸지 않음). 광고 만들기와 제품 관리 화면이 같이 쓴다.
 */
export function SpecsEditor({ productId, salesUrl, lines: saved, onChange }: {
  productId: string;
  salesUrl?: string;
  lines: SpecLine[];
  onChange: () => void;
}) {
  const repositories = useRepositories();
  const [lines, setLines] = useState<SpecLine[]>(saved);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);
  const [done, setDone] = useState(false);
  const [candidates, setCandidates] = useState<SpecCandidate[] | null>(null);
  const [selected, setSelected] = useState<number[]>([]);
  const [finding, setFinding] = useState(false);
  async function find() {
    setFinding(true); setError(null); setCandidates(null); setSelected([]);
    try {
      const found = specCandidatesOf((await repositories.product.suggestSpecs({ id: productId })).lines);
      setCandidates(found); setSelected(recommendedIndexes(found));
    }
    catch (e) { setError(e); } finally { setFinding(false); }
  }
  const problem = specsError(lines);
  const changed = !sameSpecs(lines, saved);

  async function save() {
    if (problem) return;
    setBusy(true); setError(null); setDone(false);
    try {
      const clean = cleanSpecs(lines);
      await repositories.product.setSpecs({ id: productId }, { lines: clean });
      setLines(clean); setDone(true);
      onChange();
    } catch (e) { setError(e); } finally { setBusy(false); }
  }

  function edit(next: SpecLine[]) {
    setLines(next); setDone(false);
  }

  return <div className="space-y-2">
    {salesUrl && <Button type="button" variant="secondary" busy={finding} disabled={busy} onClick={find}>판매 페이지에서 가져오기</Button>}
    {candidates !== null && <div className="space-y-2 rounded border border-line p-3">
      {candidates.length === 0 ? <p className="text-sm text-muted">판매 페이지에서 상세 정보를 찾지 못했어요. 직접 적어주세요.</p> : <>
        <p className="text-sm text-muted">찾은 {candidates.length}줄을 모두 보여 드려요. 추천한 줄을 미리 골라 두었어요. 카드에는 {SPEC_LIMITS.lines}줄까지 들어가요. 채운 뒤 저장해주세요. 지금 입력한 내용은 바뀝니다.</p>
        {candidates.map((line, i) => <label key={i} className="flex gap-2 text-sm"><input type="checkbox" checked={selected.includes(i)}
          onChange={e => setSelected(e.target.checked ? [...selected, i] : selected.filter(n => n !== i))} />
          <span>{line.label}: {line.value}
            {line.recommended && <span className="ml-1 rounded bg-accent/10 px-1 text-xs text-accent">추천</span>}
            {line.tooLong && <span className="ml-1 text-xs text-bad">카드에 넣으려면 줄여 주세요</span>}</span></label>)}
        {pickError(selected.length) && <p className="text-sm text-bad">{pickError(selected.length)}</p>}
        <Button type="button" variant="secondary" disabled={!selected.length || !!pickError(selected.length) || busy} onClick={() => {
          edit(candidates.filter((_, i) => selected.includes(i)).map(({ label, value }) => ({ label, value }))); setCandidates(null);
        }}>고른 항목 채우기</Button>
      </>}
    </div>}
    {lines.map((l, i) => <div key={i} className="grid grid-cols-[minmax(0,2fr)_minmax(0,3fr)_auto] gap-2">
      <Input aria-label={`상세 정보 ${i + 1} 항목`} maxLength={SPEC_LIMITS.label} placeholder="항목 (예: 용량)" value={l.label}
        onChange={e => edit(updateSpecLine(lines, i, { label: e.target.value }))} />
      <Input aria-label={`상세 정보 ${i + 1} 내용`} maxLength={SPEC_LIMITS.value} placeholder="내용 (예: 350ml)" value={l.value}
        onChange={e => edit(updateSpecLine(lines, i, { value: e.target.value }))} />
      <button type="button" className="px-2 text-sm text-muted hover:text-bad" aria-label={`상세 정보 ${i + 1} 지우기`}
        onClick={() => edit(removeSpecLine(lines, i))}>×</button>
    </div>)}
    <div className="flex flex-wrap items-center gap-2">
      <Button type="button" variant="secondary" disabled={lines.length >= SPEC_LIMITS.lines} onClick={() => edit(addSpecLine(lines))}>
        + 줄 더하기 ({lines.length}/{SPEC_LIMITS.lines})
      </Button>
      {(changed || busy) && <Button type="button" busy={busy} disabled={!!problem} onClick={save}>상세 정보 저장</Button>}
      {done && !changed && <span className="text-sm text-ok">저장했어요</span>}
    </div>
    {changed && problem && <p className="text-sm text-bad">{problem}</p>}
    <ErrorText error={error} />
  </div>;
}
