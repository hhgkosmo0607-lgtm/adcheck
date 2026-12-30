"use client";

import { useState, type ReactNode } from "react";
import { useRepositories } from "@/application/repositories";
import { useFactStore } from "@/application/product/use-fact-store";
import type { Genre } from "@/application/shared/types";
import { clashMessage, clashValue, groupFacts, pendingWithoutClash, replacementOf, reviewFacts, type FactReview } from "@/domain/product/facts";
import type { Clash, StoreFact } from "@/domain/product/store-types";
import { Button, Chip, cx, ErrorText, Input } from "@/ui/shared";
import { useConfirm } from "@/ui/shared/confirm";
import { FactSource } from "@/ui/shared/fact-source";
import { EvidenceOptions } from "./evidence-options";

/**
 * 제품의 사실 목록. 상태별 묶음: 값이 다른 사실(비교) → 확정 대기(확정·버리기) → 확정(고치기·지우기) → 이전 값(되돌리기·지우기).
 * 글에는 확정된 사실만 들어간다. 사실마다 출처를 보이고, 누르면 원문 인용을 펼친다.
 */
export function FactList({ productId, genre, facts, review, onChange }: { productId: string; review?: FactReview; genre?: Genre | null; facts: StoreFact[]; onChange: () => void }) {
  const ask = useConfirm();
  const store = useFactStore(productId, onChange, review);
  const groups = groupFacts(facts);
  const { clashes, duplicates, warnings, multiple } = reviewFacts(facts, review, store.refused);
  const pending = pendingWithoutClash(groups.pending, clashes);

  const [editing, setEditing] = useState<string | null>(null);

  async function remove(fact: StoreFact, retired = false) {
    const message = retired
      ? `${fact.content}\n지우면 되돌릴 수 없어요. 이 값을 쓴 예전 글은 검수에서 "없는 사실 번호"로 걸릴 수 있어요.`
      : `${fact.content}\n지우면 앞으로 만드는 글에 들어가지 않아요.`;
    const ok = await ask({ title: retired ? "이 이전 값을 지울까요?" : "이 사실을 지울까요?", message, confirmLabel: "지우기", danger: true });
    if (!ok) return;
    await store.remove(fact.id);
  }

  async function save(fact: StoreFact, input: { content: string; evidence?: string }) {
    if (await store.edit(fact.id, input)) setEditing(null);
  }

  return (
    <div className="space-y-8">
      {store.error != null && editing === null && <ErrorText error={store.error} />}

      {clashes.length > 0 && (
        <section aria-labelledby="facts-clash">
          <GroupTitle id="facts-clash" title="값이 다른 사실" count={clashes.length} tone="warn"
            sub="바꾸면 지금 값은 이전 값으로 남아요. 버리면 새 사실만 지워져요." />
          <ul className="space-y-3">
            {clashes.map(clash => (
              <ClashCard key={`${clash.pending.id}:${clash.current.id}`} clash={clash} busy={store.busy !== null}
                duplicate={duplicates.get(clash.pending.id)} multiple={multiple.has(clash.pending.id)}
                onAdopt={() => void store.adopt(clash)} onDiscard={() => void store.discard(clash.pending.id)}
                onKeepBoth={() => void store.keepBoth(clash)} />
            ))}
          </ul>
        </section>
      )}

      {pending.length > 0 && (
        <section aria-labelledby="facts-pending">
          <GroupTitle id="facts-pending" title="확정 대기" count={pending.length} tone="warn" sub="자료에서 뽑은 사실이에요. 확정해야 글에 들어가요" />
          <ul className="divide-y divide-line rounded-xl border border-line">
            {pending.map(fact => (
              <FactRow key={fact.id} fact={fact} warning={duplicates.get(fact.id)}>
                <Button size="sm" busy={store.busy === fact.id} disabled={store.busy !== null} onClick={() => void store.confirm(fact.id)}>확정</Button>
                <Button size="sm" variant="ghost" disabled={store.busy !== null} onClick={() => void store.discard(fact.id)}>버리기</Button>
              </FactRow>
            ))}
          </ul>
        </section>
      )}

      <section aria-labelledby="facts-confirmed">
        <GroupTitle id="facts-confirmed" title="확정" count={groups.confirmed.length} tone="ok" sub="글에 쓸 수 있는 사실이에요" />
        {warnings.size > 0 && (
          <p role="status" className="mb-3 rounded-lg bg-warn/10 p-3 text-sm font-medium text-warn">
            값이 다른 확정 사실이 있어요. 서로 다른 것이면 그대로 두셔도 돼요.
          </p>
        )}
        {groups.confirmed.length === 0 ? (
          <p className="rounded-xl border border-dashed border-line px-4 py-6 text-center text-sm text-muted">
            아직 확정된 사실이 없어요. 아래에 직접 적거나, 자료 탭에서 문서를 올려 주세요.
          </p>
        ) : (
          <ul className="divide-y divide-line rounded-xl border border-line">
            {groups.confirmed.map(fact => editing === fact.id ? (
              <EditFact key={fact.id} fact={fact} busy={store.busy === fact.id} error={store.error} onSave={input => void save(fact, input)} onCancel={() => setEditing(null)} />
            ) : (
              <FactRow key={fact.id} fact={fact} warning={warnings.get(fact.id)}>
                <Button size="sm" variant="ghost" aria-label={`${fact.content} 고치기`} disabled={store.busy !== null} onClick={() => setEditing(fact.id)}>고치기</Button>
                <Button size="sm" variant="ghost" aria-label={`${fact.content} 지우기`} busy={store.busy === fact.id} disabled={store.busy !== null} onClick={() => void remove(fact)}>지우기</Button>
              </FactRow>
            ))}
          </ul>
        )}
        <AddFact productId={productId} genre={genre} onAdded={onChange} />
      </section>

      {groups.retired.length > 0 && (
        <section aria-labelledby="facts-retired">
          <GroupTitle id="facts-retired" title="이전 값" count={groups.retired.length} tone="neutral" sub="새 값으로 바뀐 사실이에요. 글에 나오면 검수에서 걸려요" />
          <ul className="divide-y divide-line rounded-xl border border-line">
            {groups.retired.map(fact => {
              const now = replacementOf(fact, facts);
              return (
                <FactRow key={fact.id} fact={fact} muted note={now ? `지금 값: ${now.content}` : undefined}>
                  <Button size="sm" variant="secondary" busy={store.busy === fact.id} disabled={store.busy !== null} onClick={() => void store.restore(fact.id)}>되돌리기</Button>
                  <Button size="sm" variant="ghost" aria-label={`${fact.content} 지우기`} disabled={store.busy !== null} onClick={() => void remove(fact, true)}>지우기</Button>
                </FactRow>
              );
            })}
          </ul>
        </section>
      )}
    </div>
  );
}

function GroupTitle({ id, title, count, tone, sub }: { id: string; title: string; count: number | null; tone: "ok" | "warn" | "neutral"; sub: string }) {
  return (
    <div className="mb-3">
      <h3 id={id} className="flex items-center gap-2 text-[17px] font-bold">{title} {count !== null && <Chip tone={tone}>{count}</Chip>}</h3>
      <p className="mt-0.5 text-sm text-muted">{sub}</p>
    </div>
  );
}

/** 사실 한 줄: 내용, 출처(누르면 원문 인용·근거·주소), 오른쪽에 그 상태의 단추 */
function FactRow({ fact, children, muted, note, warning }: { fact: StoreFact; warning?: string; children?: ReactNode; muted?: boolean; note?: string }) {
  return (
    <li className="flex flex-wrap items-start gap-x-3 gap-y-2 p-3 sm:p-4">
      <div className="min-w-0 flex-1 basis-64">
        <p className={cx("text-[15px] font-medium break-words", muted && "text-muted line-through")}>{fact.content}</p>
        {warning && <p className="mt-1 text-sm font-medium text-warn">{warning}</p>}
        {note && <p className="mt-0.5 text-sm">{note}</p>}
        <FactSource fact={fact} />
      </div>
      {children && <div className="flex shrink-0 items-center gap-1.5">{children}</div>}
    </li>
  );
}

/** 확정 사실 고치기: 그 자리에서 내용·근거를 바꾼다. 출처는 그대로 남는다 */
function EditFact({ fact, busy, error, onSave, onCancel }: { fact: StoreFact; busy: boolean; error: unknown; onSave: (input: { content: string; evidence?: string }) => void; onCancel: () => void }) {
  const [content, setContent] = useState(fact.content);
  const [evidence, setEvidence] = useState(fact.evidence ?? "");
  return (
    <li className="p-3 sm:p-4">
      <form onSubmit={e => { e.preventDefault(); onSave({ content: content.trim(), evidence: evidence.trim() || undefined }); }}
        className="grid gap-2 sm:grid-cols-[1fr_1fr_auto] sm:items-end">
        <Input required maxLength={200} aria-label="사실" value={content} onChange={e => setContent(e.target.value)} autoFocus />
        <Input maxLength={200} aria-label="근거" placeholder="근거 (예: 자체 시험 결과)" value={evidence} onChange={e => setEvidence(e.target.value)} />
        <div className="flex gap-1.5">
          <Button type="submit" size="sm" busy={busy} disabled={!content.trim()}>저장</Button>
          <Button type="button" size="sm" variant="ghost" disabled={busy} onClick={onCancel}>취소</Button>
        </div>
      </form>
      {error != null && <div className="mt-2"><ErrorText error={error} /></div>}
      <p className="mt-1.5 text-xs text-muted">고친 내용은 앞으로 만드는 글과 다시 하는 검수에 쓰여요.</p>
    </li>
  );
}

/** 값이 다른 두 사실을 나란히: 지금 값 | 새 값. 새 값으로 바꾸면 옛 값은 이전 값이 된다 */
function ClashCard({ clash, busy, duplicate, multiple, onAdopt, onDiscard, onKeepBoth }: {
  clash: Clash; busy: boolean; duplicate?: string; multiple: boolean; onAdopt: () => void; onDiscard: () => void; onKeepBoth: () => void;
}) {
  return (
    <li className="rounded-xl border border-warn/40 p-3 sm:p-4">
      <p className="mb-2 font-semibold text-warn">{clashMessage(clash)}</p>
      {duplicate && <p className="mb-2 text-sm text-warn">{duplicate}</p>}
      <div className="grid gap-3 sm:grid-cols-2">
        <ClashSide title="지금 값" value={clashValue(clash.currentValue, clash.unit)} fact={clash.current} />
        <ClashSide title="새 값" value={clashValue(clash.pendingValue, clash.unit)} fact={clash.pending} fresh />
      </div>
      {multiple && <p className="mt-2 text-sm text-warn">값이 다른 확정 사실이 여러 개예요. 모두 서로 다른 것이면 둘 다 확정해도 돼요. 바꾸려면 확정 목록을 먼저 정리해 주세요.</p>}
      <div className="mt-3 flex flex-wrap gap-2">
        <Button size="sm" disabled={busy || multiple} onClick={onAdopt}>새 값으로 바꾸기</Button>
        <Button size="sm" variant="secondary" disabled={busy} onClick={onDiscard}>버리기</Button>
        <Button size="sm" variant="secondary" disabled={busy} onClick={onKeepBoth}>서로 다른 거예요, 둘 다 확정</Button>
      </div>
    </li>
  );
}

function ClashSide({ title, value, fact, fresh }: { title: string; value: string | null; fact: StoreFact; fresh?: boolean }) {
  return (
    <div className={cx("min-w-0 rounded-lg p-3", fresh ? "bg-warn/10" : "bg-wash")}>
      <p className="text-xs font-semibold text-muted">{title}</p>
      {value && <p className="mt-0.5 text-xl font-bold break-words">{value}</p>}
      <p className="mt-1 text-[15px] break-words">{fact.content}</p>
      <FactSource fact={fact} />
    </div>
  );
}

/** 직접 추가: 바로 확정·직접 입력으로 저장된다 */
function AddFact({ productId, genre, onAdded }: { productId: string; genre?: Genre | null; onAdded: () => void }) {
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
      await repositories.product.addFact({ id: productId }, { content: content.trim(), evidence: evidence.trim() || undefined });
      setContent("");
      setEvidence("");
      onAdded();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={add} className="mt-4 rounded-xl bg-wash p-3 sm:p-4">
      <p className="mb-2 text-sm font-semibold">직접 추가</p>
      <div className="grid gap-2 sm:grid-cols-[1fr_1fr_auto] sm:items-end">
        <Input required maxLength={200} aria-label="사실" placeholder="사실 (예: 보온 12시간)" value={content} onChange={(e) => setContent(e.target.value)} />
        <div>
          <EvidenceOptions genre={genre} onSelect={setEvidence} />
          <Input maxLength={200} aria-label="근거" placeholder="근거 (예: 자체 시험 결과)" value={evidence} onChange={(e) => setEvidence(e.target.value)} />
        </div>
        <Button type="submit" variant="secondary" busy={busy} disabled={!content.trim()}>추가</Button>
      </div>
      {error != null && <div className="mt-2"><ErrorText error={error} /></div>}
    </form>
  );
}
