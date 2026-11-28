"use client";

import { useRepositories } from "@/application/repositories";
import { useState } from "react";
import { Button, Card, Chip, ErrorText, Input } from "@/ui/shared";
import { FIELD, GOAL, TEMPLATE } from "@/domain/shared/labels";
import type { BriefDraft, BriefField, RequestView } from "@/application/shared/types";

/** 빈 항목을 한 번에 모아 버튼으로 묻는다. 추천값은 미리 골라둔다. */
export function BriefQuestions({ request, onUpdated }: { request: RequestView; onUpdated: (r: RequestView) => void }) {
  const repositories = useRepositories();
  const brief = request.brief!;
  const questions = brief.questions ?? [];
  const [answers, setAnswers] = useState<Partial<Record<BriefField, string>>>(() => {
    const initial: Partial<Record<BriefField, string>> = {};
    for (const q of questions) {
      const rec = q.options?.find((o) => o.recommended);
      if (q.field && rec?.value) initial[q.field] = rec.value;
    }
    return initial;
  });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(null);

  const unanswerable = questions.some((q) => !q.allowFreeText && (q.options?.length ?? 0) === 0);
  const ready = !unanswerable && questions.every((q) => q.field && answers[q.field]?.trim());

  async function submit() {
    setBusy(true);
    setError(null);
    try {
      const r = await repositories.request.answer({ id: request.id! }, { answers: answers as Record<string, string> });
      onUpdated(r);
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="space-y-5">
      <BriefSummary brief={brief} productName={request.productName} evidenceText={request.evidenceText} />
      <Card>
        <h2 className="mb-1 text-lg font-bold">몇 가지만 골라주세요</h2>
        <p className="mb-5 text-sm text-muted">답을 주시기 전에는 만들지 않아요.</p>
        <div className="space-y-6">
          {questions.map((q) => (
            <div key={q.field}>
              <p className="mb-2 font-semibold">{q.prompt}</p>
              {q.options && q.options.length > 0 && (
                <div className="flex flex-wrap gap-2">
                  {q.options.map((o) => {
                    const selected = answers[q.field!] === o.value;
                    return (
                      <button
                        key={o.value}
                        type="button"
                        onClick={() => setAnswers({ ...answers, [q.field!]: o.value })}
                        className={`rounded-xl border px-3.5 py-2 text-left text-[15px] transition ${
                          selected ? "border-accent bg-tint font-semibold text-accent-strong" : "border-line bg-surface hover:border-accent"
                        }`}
                      >
                        {o.label}
                        {o.recommended && <span className={`ml-1.5 text-xs ${selected ? "text-accent-strong/80" : "text-accent"}`}>추천</span>}
                      </button>
                    );
                  })}
                </div>
              )}
              {q.allowFreeText && (
                <Input
                  maxLength={300}
                  placeholder="직접 입력"
                  value={answers[q.field!] ?? ""}
                  onChange={(e) => setAnswers({ ...answers, [q.field!]: e.target.value })}
                />
              )}
              {!q.allowFreeText && (q.options?.length ?? 0) === 0 && (
                <a href={`/products/${brief.productId ?? ""}`} className="text-sm font-semibold text-accent">
                  제품 사실 적으러 가기 →
                </a>
              )}
            </div>
          ))}
        </div>
        <div className="mt-6">
          <ErrorText error={error} />
          <Button onClick={submit} busy={busy} disabled={!ready} className="mt-3 w-full sm:w-auto">
            이대로 만들기
          </Button>
        </div>
      </Card>
    </div>
  );
}

/** 지금까지 정해진 브리프. 서비스가 채운 값에는 (자동) 표시. */
export function BriefSummary({
  brief,
  productName,
  evidenceText,
}: {
  brief: BriefDraft;
  productName?: string;
  evidenceText?: string;
}) {
  const auto = new Set(brief.autoFilled ?? []);
  const rows: [BriefField, string | undefined][] = [
    ["GOAL", brief.goal ? GOAL[brief.goal] : undefined],
    ["TEMPLATE", brief.template ? TEMPLATE[brief.template] : undefined],
    ["KEY_MESSAGE", brief.keyMessage],
    ["EVIDENCE", brief.evidence?.length ? (evidenceText ?? brief.evidence.join(", ")) : undefined],
    ["TARGET", brief.target ?? "브랜드 기본값"],
    ["TONE", brief.tone ?? "브랜드 기본값"],
  ];
  return (
    <Card>
      <h2 className="mb-3 text-sm font-bold text-muted">브리프</h2>
      <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2 text-[15px]">
        {productName && (
          <div className="contents">
            <dt className="text-muted">제품</dt>
            <dd>{productName}</dd>
          </div>
        )}
        {rows.map(([field, value]) => (
          <div key={field} className="contents">
            <dt className="text-muted">{FIELD[field]}</dt>
            <dd className="flex flex-wrap items-center gap-x-2 gap-y-1">
              <span>{value ?? <span className="text-muted/60">—</span>}</span>
              {value && auto.has(field) && <Chip>자동</Chip>}
            </dd>
          </div>
        ))}
        {(brief.notes?.length ?? 0) > 0 && (
          <div className="contents">
            <dt className="text-muted">참고 사항</dt>
            <dd>{brief.notes!.join(" · ")}</dd>
          </div>
        )}
        {(brief.mixedLayout?.omitted?.length ?? 0) > 0 && (
          <div className="contents">
            <dt className="text-muted">빠진 카드</dt>
            <dd>{brief.mixedLayout!.omitted!.map(o => o.reason).join(" · ")}</dd>
          </div>
        )}
      </dl>
    </Card>
  );
}
