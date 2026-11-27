"use client";

import { useState } from "react";
import { useRepositories } from "@/application/repositories";
import { suggestionSource, type FactSourceInput } from "@/domain/product/facts";
import { Button, ErrorText } from "@/ui/shared";

/** warning: 판매 페이지에만 근거가 있는 최상급·효능 표현 경고 (서버가 붙임) */
type Suggestion = { content: string; evidence: string; quote?: string; warning?: string; source?: FactSourceInput };

/**
 * 판매 링크에서 사실 가져오기: 판매 페이지를 읽어 후보를 보여 주고, 고른 것만 저장한다.
 * 고른 후보는 바로 확정으로 들어간다 (docs/store-flow.md 2장).
 */
export function LinkFacts({ productId, salesUrl, onAdded, onNeedLink }: { productId: string; salesUrl?: string | null; onAdded: () => void; onNeedLink: () => void }) {
  const repositories = useRepositories();
  const [suggestions, setSuggestions] = useState<Suggestion[] | null>(null);
  const [picked, setPicked] = useState<Set<number>>(new Set());
  const [note, setNote] = useState<string | null>(null);
  const [busy, setBusy] = useState<"find" | "save" | null>(null);
  const [done, setDone] = useState<number | null>(null);
  const [error, setError] = useState<unknown>(null);

  if (!salesUrl) {
    return (
      <p className="text-sm text-muted">
        기본 정보에 판매 링크를 넣으면 판매 페이지에서 사실을 가져올 수 있어요.{" "}
        <button type="button" onClick={onNeedLink} className="font-semibold text-accent hover:underline">판매 링크 넣으러 가기</button>
      </p>
    );
  }

  async function find() {
    setBusy("find");
    setError(null);
    setDone(null);
    try {
      const result = await repositories.product.suggestFacts({ id: productId });
      const list = (result.suggestions ?? []).filter(s => s.content && s.evidence)
        .map(s => ({ content: s.content!, evidence: s.evidence!, quote: s.quote ?? undefined, warning: s.warning ?? undefined, source: suggestionSource(s) }));
      setSuggestions(list);
      setPicked(new Set());
      setNote(result.note ?? (list.length === 0 ? "판매 페이지에서 사실 후보를 찾지 못했어요. 직접 적거나 문서를 올려 주세요" : null));
    } catch (e) {
      setError(e);
    } finally {
      setBusy(null);
    }
  }

  async function save() {
    if (!suggestions) return;
    setBusy("save");
    setError(null);
    let saved = 0;
    try {
      for (const [i, s] of suggestions.entries()) {
        if (!picked.has(i)) continue;
        await repositories.product.addFact({ id: productId }, { content: s.content, evidence: s.evidence, source: s.source });
        saved++;
        // 하나씩 저장 표시를 지워, 중간에 실패해 다시 눌러도 같은 사실이 두 번 저장되지 않게 한다
        setPicked(prev => { const next = new Set(prev); next.delete(i); return next; });
      }
      setSuggestions(null);
      setDone(saved);
    } catch (e) {
      setError(e);
    } finally {
      setBusy(null);
      if (saved > 0) onAdded();
    }
  }

  return (
    <div className="space-y-3">
      <p className="truncate text-sm text-muted">{salesUrl}</p>
      {suggestions === null ? (
        <Button variant="secondary" busy={busy === "find"} onClick={() => void find()}>{busy === "find" ? "판매 페이지를 읽는 중…" : "판매 링크에서 가져오기"}</Button>
      ) : (
        <>
          {suggestions.length > 0 && (
            <ul className="divide-y divide-line rounded-xl border border-line">
              {suggestions.map((s, i) => (
                <li key={i}>
                  <label className="flex cursor-pointer items-start gap-3 p-3">
                    <input type="checkbox" className="mt-1" checked={picked.has(i)}
                      onChange={() => setPicked(prev => { const next = new Set(prev); if (next.has(i)) next.delete(i); else next.add(i); return next; })} />
                    <span className="min-w-0">
                      <span className="block text-[15px] font-medium break-words">{s.content}</span>
                      <span className="block text-sm break-words text-muted">{s.quote ? `“${s.quote}”` : `근거: ${s.evidence}`}</span>
                      {s.warning && <span className="mt-1 block text-sm text-warn">{s.warning}</span>}
                    </span>
                  </label>
                </li>
              ))}
            </ul>
          )}
          <div className="flex flex-wrap gap-2">
            {suggestions.length > 0 && <Button busy={busy === "save"} disabled={picked.size === 0} onClick={() => void save()}>{picked.size}개 사실로 넣기</Button>}
            <Button variant="ghost" disabled={busy !== null} onClick={() => setSuggestions(null)}>닫기</Button>
          </div>
        </>
      )}
      {note && <p className="rounded-lg bg-warn/10 px-3.5 py-2.5 text-sm text-warn">{note}</p>}
      {done != null && done > 0 && <p role="status" className="text-sm text-ok">사실 {done}개를 넣었어요. 사실 목록의 ‘확정’에서 볼 수 있어요</p>}
      <ErrorText error={error} />
    </div>
  );
}
