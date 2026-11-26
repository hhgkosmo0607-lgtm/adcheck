"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { Button, cx, ErrorText, Input } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";
import { EvidenceOptions } from "./evidence-options";
import type { Genre, BrandFact } from "@/application/shared/types";

/**
 * 장점 고르기. 제품의 장점을 적고, 광고에서 가장 강조할 것 하나를 고른다.
 * AI는 여기 적힌 장점만 광고에 쓴다. 강조할 장점은 근거가 있어야 한다.
 * selectable=false면 고르기 없이 목록 관리만 한다 (제품 관리 화면).
 */
export function FactsPicker({
  productId,
  genre,
  facts,
  selectedCode,
  onSelect,
  onChange,
  selectable = true,
  itemLabel = "장점",
}: {
  productId: string;
  genre?: Genre | null;
  facts: BrandFact[];
  selectedCode?: string | null;
  onSelect?: (code: string) => void;
  onChange: () => void;
  selectable?: boolean;
  /** 제작 화면에서는 특징, 기존 제품 관리 화면에서는 장점으로 표시한다 */
  itemLabel?: string;
}) {
  const repositories = useRepositories();
  const [content, setContent] = useState("");
  const [evidence, setEvidence] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  async function add(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const f = await repositories.product.addFact({ id: productId }, { content: content.trim(), evidence: evidence.trim() || undefined });
      setContent("");
      setEvidence("");
      // 첫 장점은 바로 강조할 장점으로 고른다
      if (selectable && !selectedCode && f.code) onSelect?.(f.code);
      onChange();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-3">
      {facts.length > 0 && (
        <ul className="divide-y divide-line rounded-xl border border-line">
          {facts.map((f) => (
            <FactRow
              key={f.id}
              productId={productId}
              genre={genre}
              fact={f}
              selectable={selectable}
              itemLabel={itemLabel}
              selected={selectedCode === f.code}
              onSelect={() => onSelect?.(f.code!)}
              onChange={onChange}
            />
          ))}
        </ul>
      )}
      <form onSubmit={add} className="grid gap-2 sm:grid-cols-[1fr_1fr_auto]">
        <Input required maxLength={200} placeholder={`${itemLabel} (예: 보온 12시간)`} value={content} onChange={(e) => setContent(e.target.value)} />
        <div>
          <EvidenceOptions genre={genre} onSelect={setEvidence} />
          <Input maxLength={200} placeholder="근거 (예: 자체 시험 결과)" value={evidence} onChange={(e) => setEvidence(e.target.value)} />
        </div>
        <Button type="submit" variant="secondary" busy={busy} disabled={!content.trim()}>
          추가
        </Button>
      </form>
      <ErrorText error={error} />
    </div>
  );
}

function FactRow({
  productId,
  genre,
  fact,
  selectable,
  itemLabel,
  selected,
  onSelect,
  onChange,
}: {
  productId: string;
  genre?: Genre | null;
  fact: BrandFact;
  selectable: boolean;
  itemLabel: string;
  selected: boolean;
  onSelect: () => void;
  onChange: () => void;
}) {
  const repositories = useRepositories();
  const ask = useConfirm();
  const [evidence, setEvidence] = useState("");
  const [error, setError] = useState<unknown>(null);
  const path = { id: productId, factId: fact.id! };
  const needsEvidence = selected && !fact.evidence;

  async function saveEvidence() {
    try {
      await repositories.product.updateFact(path, { content: fact.content!, evidence: evidence.trim() });
      onChange();
    } catch (err) {
      setError(err);
    }
  }

  return (
    <li className={cx("p-3", selected && "bg-background")}>
      <div className="flex items-start gap-3">
        {selectable && (
          <input type="radio" name="key-fact" className="mt-1.5" checked={selected} onChange={onSelect} aria-label={`${fact.content} 강조하기`} />
        )}
        <button type="button" className="flex-1 text-left" onClick={selectable ? onSelect : undefined}>
          <span className="font-medium">{fact.content}</span>
          {selected && <span className="ml-2 text-xs font-semibold text-accent">가장 강조</span>}
          <span className="block text-sm text-muted">{fact.evidence ? `근거: ${fact.evidence}` : "근거 없음"}</span>
        </button>
        <button
          type="button"
          className="text-sm text-muted hover:text-bad"
          onClick={async () => {
            const ok = await ask({ title: `이 ${itemLabel}을 지울까요?`, message: fact.content, confirmLabel: "지우기", danger: true });
            if (!ok) return;
            await repositories.product.removeFact(path);
            onChange();
          }}
        >
          삭제
        </button>
      </div>
      {needsEvidence && (
        <div className="mt-2 pl-7">
          <EvidenceOptions genre={genre} onSelect={setEvidence} />
          <div className="flex gap-2">
            <Input maxLength={200} placeholder="강조하려면 근거가 필요해요 (예: 자체 시험 결과)" value={evidence} onChange={(e) => setEvidence(e.target.value)} />
            <Button type="button" variant="secondary" disabled={!evidence.trim()} onClick={saveEvidence}>
              저장
            </Button>
          </div>
        </div>
      )}
      <ErrorText error={error} />
    </li>
  );
}
